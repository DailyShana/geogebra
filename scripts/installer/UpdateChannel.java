import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.jar.JarFile;
import java.util.regex.Pattern;
import java.util.zip.ZipInputStream;

final class UpdateChannel {
    static final String RELEASES = "https://github.com/DailyShana/geogebra/releases/";
    static final String FEED = "geogebra-windows-update.properties";
    static final String PAYLOAD = "GeoGebra-Classic-5-Windows-update.zip";
    static final String INSTALLER = "GeoGebra-Classic-5-Windows-x86_64-Setup.exe";

    private static final long MAX_ZIP_BYTES = 128L << 20;
    private static final int MAX_JARS = 128;
    private static final Pattern JAR_NAME = Pattern.compile("[A-Za-z0-9_.-]+\\.jar");
    private static final Set<String> HOSTS = Set.of("github.com",
            "release-assets.githubusercontent.com", "objects.githubusercontent.com");
    private static final Pattern TAG = Pattern.compile("mod-v(\\d{1,8})\\.(\\d{1,8})\\.(\\d{1,8})\\.(\\d{1,8})-(\\d{1,8})");

    record Version(String tag, List<Integer> parts) implements Comparable<Version> {
        static Version parse(String tag) {
            var match = TAG.matcher(tag);
            if (!match.matches()) {
                throw new IllegalArgumentException("Invalid version tag: " + tag);
            }
            return new Version(tag, List.of(Integer.parseInt(match.group(1)),
                    Integer.parseInt(match.group(2)), Integer.parseInt(match.group(3)),
                    Integer.parseInt(match.group(4)), Integer.parseInt(match.group(5))));
        }

        @Override
        public int compareTo(Version other) {
            for (int i = 0; i < parts.size(); i++) {
                int order = Integer.compare(parts.get(i), other.parts.get(i));
                if (order != 0) {
                    return order;
                }
            }
            return 0;
        }
    }

    record Feed(Version version, int generation, long size, byte[] sha256) {
        boolean requiresInstaller(Version installed, int installedGeneration) {
            return generation > installedGeneration || !version.parts().subList(0, 2)
                    .equals(installed.parts().subList(0, 2));
        }
    }

    static Feed latest(String publicKey) throws Exception {
        byte[] manifest = smallAsset(FEED);
        byte[] signature = smallAsset(FEED + ".sig");
        return verifyFeed(manifest, signature, publicKey);
    }

    static Feed verifyFeed(byte[] manifest, byte[] signature, String publicKey) throws Exception {
        var key = KeyFactory.getInstance("Ed25519").generatePublic(
                new X509EncodedKeySpec(Base64.getDecoder().decode(publicKey)));
        Signature verifier = Signature.getInstance("Ed25519");
        verifier.initVerify(key);
        verifier.update(manifest);
        if (!verifier.verify(signature)) {
            throw new IOException("The release manifest signature is invalid");
        }
        var metadata = new Properties();
        metadata.load(new ByteArrayInputStream(manifest));
        Version version = Version.parse(metadata.getProperty("tag", ""));
        int generation = Integer.parseInt(metadata.getProperty("installerGeneration", ""));
        long size = Long.parseLong(metadata.getProperty("size", ""));
        byte[] digest = HexFormat.of().parseHex(metadata.getProperty("sha256", ""));
        if (generation < 1 || size < 1 || size > MAX_ZIP_BYTES || digest.length != 32) {
            throw new IOException("Invalid release manifest");
        }
        return new Feed(version, generation, size, digest);
    }

    static void stage(Feed feed, Path work, Path jars) throws Exception {
        Path archive = work.resolve(PAYLOAD);
        try (var output = Files.newOutputStream(archive)) {
            if (readAsset(URI.create(RELEASES + "download/" + feed.version().tag() + "/" + PAYLOAD),
                    output, feed.size()) != feed.size()) {
                throw new IOException("The update archive size does not match its manifest");
            }
        }
        unpackVerified(archive, feed, jars);
    }

    static void unpackVerified(Path archive, Feed feed, Path jars) throws Exception {
        byte[] digest;
        try (var input = Files.newInputStream(archive)) {
            var hasher = MessageDigest.getInstance("SHA-256");
            copyLimited(new DigestInputStream(input, hasher), OutputStream.nullOutputStream(), MAX_ZIP_BYTES);
            digest = hasher.digest();
        }
        if (Files.size(archive) != feed.size() || !MessageDigest.isEqual(digest, feed.sha256())) {
            throw new IOException("The downloaded update hash does not match its manifest");
        }
        Files.createDirectory(jars);
        long remaining = MAX_ZIP_BYTES;
        int count = 0;
        try (var zip = new ZipInputStream(Files.newInputStream(archive))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (entry.isDirectory() || !JAR_NAME.matcher(entry.getName()).matches() || ++count > MAX_JARS) {
                    throw new IOException("Unexpected file in the application update");
                }
                try (var output = Files.newOutputStream(jars.resolve(entry.getName()),
                        java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE)) {
                    remaining -= copyLimited(zip, output, remaining);
                }
            }
        }
        verifyClassPath(jars);
    }

    private static void verifyClassPath(Path jars) throws IOException {
        try (var app = new JarFile(jars.resolve("geogebra.jar").toFile())) {
            var attributes = app.getManifest().getMainAttributes();
            if (!"org.geogebra.desktop.GeoGebra3D".equals(attributes.getValue("Main-Class"))
                    || app.getJarEntry("org/geogebra/desktop/GeoGebra3D.class") == null) {
                throw new IOException("The update has no GeoGebra entry point");
            }
            for (String dependency : attributes.getValue("Class-Path").split(" +")) {
                if (!JAR_NAME.matcher(dependency).matches() || !Files.isRegularFile(jars.resolve(dependency))) {
                    throw new IOException("Missing or invalid JAR dependency: " + dependency);
                }
            }
        }
    }

    private static byte[] smallAsset(String name) throws IOException {
        var output = new java.io.ByteArrayOutputStream();
        readAsset(URI.create(RELEASES + "latest/download/" + name), output, 16_384);
        return output.toByteArray();
    }

    private static long readAsset(URI uri, OutputStream output, long maxBytes) throws IOException {
        for (int redirect = 0; redirect < 6; redirect++) {
            if (!"https".equals(uri.getScheme()) || uri.getHost() == null
                    || !HOSTS.contains(uri.getHost()) || uri.getUserInfo() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)) {
                throw new IOException("Unexpected host in the GitHub release download");
            }
            var connection = (HttpURLConnection) uri.toURL().openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(20_000);
            try {
                int code = connection.getResponseCode();
                if (code >= 300 && code < 400 && connection.getHeaderField("Location") != null) {
                    uri = uri.resolve(connection.getHeaderField("Location"));
                } else if (code == 200) {
                    try (var input = connection.getInputStream()) {
                        return copyLimited(input, output, maxBytes);
                    }
                } else {
                    throw new IOException("GitHub release download failed with HTTP " + code);
                }
            } finally {
                connection.disconnect();
            }
        }
        throw new IOException("Too many redirects for the GitHub release asset");
    }

    private static long copyLimited(InputStream input, OutputStream output, long maxBytes) throws IOException {
        byte[] buffer = new byte[16_384];
        long count = 0;
        for (int length; (length = input.read(buffer)) != -1;) {
            if ((count += length) > maxBytes) {
                throw new IOException("GitHub release asset exceeds its expected size");
            }
            output.write(buffer, 0, length);
        }
        return count;
    }
}
