import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.WRITE;

public final class InstalledGeoGebra {
    private static final String TITLE = "GeoGebra Classic 5 Updates";

    private final Path app;
    private final Path data;
    private final Path versions;
    private final UpdateChannel.Version bundled;
    private final int generation;
    private final String publicKey;

    private InstalledGeoGebra(Path app, Path data) throws IOException {
        this.app = app;
        this.data = data;
        var config = read(app.resolve("installer.properties"));
        bundled = UpdateChannel.Version.parse(config.getProperty("tag", ""));
        generation = Integer.parseInt(config.getProperty("installerGeneration", ""));
        publicKey = config.getProperty("publicKey", "");
        versions = data.resolve("updates").resolve(bundled.tag());
        Files.createDirectories(versions);
    }

    public static void main(String[] args) {
        try {
            Path app = Path.of(InstalledGeoGebra.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI()).getParent();
            Path data = Path.of(System.getenv("LOCALAPPDATA"), "DailyShana", "GeoGebraClassic5");
            var launcher = new InstalledGeoGebra(app, data);
            if (Arrays.equals(args, new String[] {"--updates"})) {
                SwingUtilities.invokeAndWait(() -> launcher.settings());
            } else {
                System.exit(launcher.launch(args));
            }
        } catch (Exception e) {
            e.printStackTrace();
            if (!Arrays.asList(args).contains("--v")) {
                JOptionPane.showMessageDialog(null, "GeoGebra could not start. " + e.getMessage(),
                        TITLE, JOptionPane.ERROR_MESSAGE);
            }
            System.exit(1);
        }
        System.exit(0);
    }

    private int launch(String[] args) throws IOException, InterruptedException {
        String active = bundled.tag();
        try {
            active = state(this::activate);
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("Could not read GeoGebra update state: " + e.getMessage());
        }
        Path jars = appFor(active);
        Path prefs = Path.of(System.getenv("APPDATA"), "GeoGebra 5.4 mod", "prefs");
        var command = new ArrayList<>(List.of(app.resolve("jre/bin/java.exe").toString(),
                "-Xms32m", "-Xmx1024m",
                "--add-exports=java.base/java.lang=ALL-UNNAMED",
                "--add-exports=java.desktop/sun.awt=ALL-UNNAMED",
                "--add-exports=java.desktop/sun.awt.windows=ALL-UNNAMED",
                "--add-exports=java.desktop/sun.java2d=ALL-UNNAMED",
                "--enable-native-access=ALL-UNNAMED",
                "-Dgeogebra.disableUpstreamUpdates=true",
                "-Dgeogebra.installedPrefsDir=" + prefs,
                "-Dgeogebra.legacyPrefsFile=" + data.resolve("geogebra.properties"),
                "-cp", jars.resolve("geogebra.jar").toString(), "org.geogebra.desktop.GeoGebra3D",
                "--versionCheckAllow=false"));
        command.addAll(Arrays.asList(args));
        var child = new ProcessBuilder(command).inheritIO().start();
        if (!Arrays.asList(args).contains("--v")) {
            var worker = new Thread(this::checkForUpdate, "GeoGebra update check");
            worker.setDaemon(true);
            worker.start();
        }
        return child.waitFor();
    }

    private String activate(Properties settings, Properties state) {
        String active = active(state);
        String pending = state.getProperty("pending");
        if (checksEnabled(settings) && pending != null) {
            state.remove("pending");
            if (newerThan(pending, active) && usable(pending)) {
                state.setProperty("previous", active);
                state.setProperty("active", pending);
                return pending;
            }
        }
        return active;
    }

    private void checkForUpdate() {
        try (var channel = FileChannel.open(versions.resolve("download.lock"), CREATE, WRITE);
             var lock = channel.tryLock()) {
            if (lock == null || !state((settings, state) -> checksEnabled(settings))) {
                return;
            }
            // A previous launch may have exited while its background download was in progress.
            if (Files.exists(versions.resolve("download"))) {
                removeTree(versions.resolve("download"));
            }
            var feed = UpdateChannel.latest(publicKey);
            String tag = feed.version().tag();
            if (feed.generation() < generation
                    || !state((settings, state) -> eligible(settings, state, tag))) {
                return;
            }
            if (feed.requiresInstaller(bundled, generation)) {
                SwingUtilities.invokeLater(() -> showInstallerUpdate(tag));
                return;
            }

            Path download = Files.createDirectory(versions.resolve("download"));
            try {
                Path jars = download.resolve("jars");
                if (!usable(tag)) {
                    UpdateChannel.stage(feed, download, jars);
                }
                state((settings, state) -> {
                    if (eligible(settings, state, tag)) {
                        if (!usable(tag)) {
                            Files.move(jars, appFor(tag), ATOMIC_MOVE);
                        }
                        state.setProperty("pending", tag);
                    }
                    return null;
                });
            } finally {
                removeTree(download);
            }
        } catch (Exception e) {
            System.err.println("GeoGebra update check failed: " + e.getMessage());
        }
    }

    private void showInstallerUpdate(String tag) {
        try {
            boolean notify = state((settings, state) -> {
                if (!eligible(settings, state, tag) || tag.equals(state.getProperty("notified"))) {
                    return false;
                }
                state.setProperty("notified", tag);
                return true;
            });
            if (notify) {
                int answer = JOptionPane.showOptionDialog(null,
                        "<html>A new GeoGebra installer is available (" + tag + ").<br>"
                                + "Download it from DailyShana GeoGebra Releases and run it to upgrade.</html>",
                        TITLE, JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null,
                        new String[] {"Open download page", "Later"}, "Open download page");
                if (answer == 0) {
                    browse("tag/" + tag);
                }
            }
        } catch (Exception e) {
            showError(e);
        }
    }

    private void settings() {
        try {
            boolean enabled = state((settings, state) -> checksEnabled(settings));
            var checkbox = new JCheckBox("Check for updates automatically", enabled);
            checkbox.setEnabled(!publicKey.isBlank());
            String active = state((settings, state) -> active(state));
            var status = new JLabel("Current version: " + active);
            var rollback = new JButton("Revert to the previous version");
            rollback.setEnabled(state((settings, state) -> canRollback(state)));
            rollback.addActionListener(event -> {
                try {
                    String tag = state((settings, state) -> rollback(state));
                    status.setText("Version for the next launch: " + tag);
                    rollback.setEnabled(false);
                } catch (IOException e) {
                    showError(e);
                }
            });
            var releases = new JButton("Browse installers");
            releases.addActionListener(event -> {
                try {
                    browse("");
                } catch (Exception e) {
                    showError(e);
                }
            });
            checkbox.addActionListener(event -> {
                try {
                    state((settings, state) -> {
                        settings.setProperty("enabled", Boolean.toString(checkbox.isSelected()));
                        return null;
                    });
                } catch (IOException e) {
                    checkbox.setSelected(!checkbox.isSelected());
                    showError(e);
                }
            });
            var message = new ArrayList<>(List.of(checkbox, status, rollback, releases));
            if (publicKey.isBlank()) {
                message.add(1, new JLabel("This installer has no release signing key configured."));
            }
            JOptionPane.showMessageDialog(null, message.toArray(), TITLE, JOptionPane.PLAIN_MESSAGE);
        } catch (IOException e) {
            showError(e);
        }
    }

    private String rollback(Properties state) {
        String current = active(state);
        if (!canRollback(state)) {
            return current;
        }
        String previous = state.getProperty("previous");
        state.setProperty("active", previous);
        // Ignore the reverted release, including if the same release is still in the feed.
        state.setProperty("reverted", current);
        state.remove("previous");
        state.remove("pending");
        return previous;
    }

    private boolean canRollback(Properties state) {
        String previous = state.getProperty("previous");
        return previous != null && !previous.equals(active(state)) && usable(previous);
    }

    private boolean checksEnabled(Properties settings) {
        return !publicKey.isBlank() && Boolean.parseBoolean(settings.getProperty("enabled", "true"));
    }

    private boolean eligible(Properties settings, Properties state, String tag) {
        return checksEnabled(settings) && newerThan(tag, active(state))
                && newerThan(tag, state.getProperty("reverted", bundled.tag()))
                && newerThan(tag, state.getProperty("pending", bundled.tag()));
    }

    private static boolean newerThan(String candidate, String reference) {
        try {
            return UpdateChannel.Version.parse(candidate).compareTo(UpdateChannel.Version.parse(reference)) > 0;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private String active(Properties state) {
        String tag = state.getProperty("active", bundled.tag());
        return usable(tag) ? tag : bundled.tag();
    }

    private boolean usable(String tag) {
        try {
            return Files.isRegularFile(appFor(tag).resolve("geogebra.jar"));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private Path appFor(String tag) {
        UpdateChannel.Version.parse(tag);
        return tag.equals(bundled.tag()) ? app : versions.resolve(tag);
    }

    @FunctionalInterface
    private interface StateAction<T> {
        T run(Properties settings, Properties state) throws IOException;
    }

    private synchronized <T> T state(StateAction<T> action) throws IOException {
        Path settingsFile = data.resolve("updates.properties");
        Path stateFile = versions.resolve("state.properties");
        try (var channel = FileChannel.open(data.resolve("state.lock"), CREATE, WRITE);
             var lock = channel.lock()) {
            var settings = read(settingsFile);
            var state = read(stateFile);
            var originalSettings = (Properties) settings.clone();
            var originalState = (Properties) state.clone();
            T result = action.run(settings, state);
            if (!settings.equals(originalSettings)) {
                write(settingsFile, settings);
            }
            if (!state.equals(originalState)) {
                write(stateFile, state);
            }
            return result;
        }
    }

    private static Properties read(Path path) throws IOException {
        var properties = new Properties();
        if (Files.exists(path)) {
            try (var input = Files.newInputStream(path)) {
                properties.load(input);
            }
        }
        return properties;
    }

    private static void write(Path path, Properties properties) throws IOException {
        Path temp = Files.createTempFile(path.getParent(), path.getFileName().toString(), ".tmp");
        try {
            try (var output = Files.newOutputStream(temp)) {
                properties.store(output, null);
            }
            Files.move(temp, path, ATOMIC_MOVE, REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void removeTree(Path tree) throws IOException {
        List<Path> entries;
        try (var paths = Files.walk(tree)) {
            entries = paths.sorted(Comparator.reverseOrder()).toList();
        }
        for (Path entry : entries) {
            Files.delete(entry);
        }
    }

    private static void browse(String release) throws IOException {
        Desktop.getDesktop().browse(URI.create(UpdateChannel.RELEASES + release));
    }

    private static void showError(Exception e) {
        JOptionPane.showMessageDialog(null, e.getMessage(), TITLE, JOptionPane.ERROR_MESSAGE);
    }
}
