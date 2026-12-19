/*
 * GeoGebra - Dynamic Mathematics for Everyone
 * Copyright (c) GeoGebra GmbH, Altenbergerstr. 69, 4040 Linz, Austria
 * https://www.geogebra.org
 *
 * This file is licensed by GeoGebra GmbH under the EUPL 1.2 licence and
 * may be used under the EUPL 1.2 in compatible projects (see Article 5
 * and the Appendix of EUPL 1.2 for details).
 * You may obtain a copy of the licence at:
 * https://interoperable-europe.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Note: The overall GeoGebra software package is free to use for
 * non-commercial purposes only.
 * See https://www.geogebra.org/license for full licensing details
 */

package org.geogebra.desktop.gui.dialog;

import java.awt.EventQueue;
import java.awt.SecondaryLoop;
import java.awt.Toolkit;
import java.awt.Window;
import java.io.File;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

import org.geogebra.common.util.debug.Log;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.StringArray;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;

/** Calls the Windows Common Item Dialog for opening and saving files. */
public final class WindowsFileDialog {
	private static final int COINIT_APARTMENTTHREADED = 2;
	private static final int CLSCTX_INPROC_SERVER = 1;
	private static final int CANCELLED = 0x800704C7;
	private static final int SIGDN_FILESYSPATH = 0x80058000;
	private static final int FOS_OVERWRITEPROMPT = 0x2;
	private static final int FOS_NOCHANGEDIR = 0x8;
	private static final int FOS_PICKFOLDERS = 0x20;
	private static final int FOS_FORCEFILESYSTEM = 0x40;
	private static final int FOS_ALLOWMULTISELECT = 0x200;
	private static final int FOS_PATHMUSTEXIST = 0x800;
	private static final int FOS_FILEMUSTEXIST = 0x1000;

	private static final UUID FILE_OPEN_DIALOG =
			UUID.fromString("dc1c5a9c-e88a-4dde-a5a1-60f82a20aef7");
	private static final UUID IFILE_OPEN_DIALOG =
			UUID.fromString("d57c7288-d4ad-4768-be02-9d969532d960");
	private static final UUID FILE_SAVE_DIALOG =
			UUID.fromString("c0b4e2f3-ba21-4773-8dba-335ec946eb8b");
	private static final UUID IFILE_SAVE_DIALOG =
			UUID.fromString("84bccd23-5fde-4cdb-aea4-af64b83d78ab");
	private static final UUID ISHELL_ITEM =
			UUID.fromString("43826d1e-e718-42ee-bc55-a1e261c37bfe");

	// Method indices include the slots of the inherited COM interfaces.
	private static final int RELEASE = 2; // IUnknown
	private static final int SHOW = 3; // IModalWindow
	private static final int SET_FILE_TYPES = 4; // IFileDialog
	private static final int SET_FILE_TYPE_INDEX = 5;
	private static final int GET_FILE_TYPE_INDEX = 6;
	private static final int SET_OPTIONS = 9;
	private static final int GET_OPTIONS = 10;
	private static final int SET_FOLDER = 12;
	private static final int SET_FILE_NAME = 15;
	private static final int SET_TITLE = 17;
	private static final int GET_RESULT = 20;
	private static final int SET_DEFAULT_EXTENSION = 22;
	private static final int GET_RESULTS = 27; // IFileOpenDialog
	private static final int GET_DISPLAY_NAME = 5; // IShellItem
	private static final int GET_COUNT = 7; // IShellItemArray
	private static final int GET_ITEM_AT = 8;

	private static volatile File lastDirectory;

	private WindowsFileDialog() {
	}

	/** A label and a semicolon-delimited Windows file pattern. */
	public record Filter(String label, String pattern) { }

	/** The selection and its zero-based filter index. No files means the user cancelled. */
	public record Selection(File[] files, int filterIndex) {
		/** @return the selected file or folder, or null on cancellation */
		public File firstFile() {
			return files.length == 0 ? null : files[0];
		}
	}

	/** The initial save filter, its extension and whether Windows should confirm overwrites. */
	public record SaveOptions(int filterIndex, String extension, boolean promptOverwrite) { }

	private enum Mode { OPEN_FILES, OPEN_FILE, SELECT_FOLDER, SAVE }

	/**
	 * Shows an owned file dialog on a separate COM apartment while Swing processes events.
	 * @param owner the visible top-level window
	 * @param title dialog title
	 * @param directory fallback folder, if no recent folder is available
	 * @param filename initial filename, if any
	 * @param filters file types in display order
	 * @return selection, or null if the native dialog is unavailable
	 */
	public static Selection open(Window owner, String title, File directory, String filename,
			List<Filter> filters) {
		return choose(owner, title, directory, filename, filters, Mode.OPEN_FILES, null);
	}

	/**
	 * @param owner the visible top-level window
	 * @param title dialog title
	 * @param directory fallback folder, if no recent folder is available
	 * @param filters file types in display order
	 * @return selection, or null if the native dialog is unavailable
	 */
	public static Selection openSingle(Window owner, String title, File directory, List<Filter> filters) {
		return choose(owner, title, directory, null, filters, Mode.OPEN_FILE, null);
	}

	/**
	 * @param owner the visible top-level window
	 * @param directory fallback folder, if no recent folder is available
	 * @return selection, or null if the native dialog is unavailable
	 */
	public static Selection selectFolder(Window owner, File directory) {
		return choose(owner, null, directory, null, List.of(), Mode.SELECT_FOLDER, null);
	}

	/**
	 * @param owner the visible top-level window
	 * @param title dialog title
	 * @param directory fallback folder, if no recent folder is available
	 * @param filename initial filename, if any
	 * @param filters file types in display order
	 * @param options save options
	 * @return selection, or null if the native dialog is unavailable
	 */
	public static Selection save(Window owner, String title, File directory, String filename,
			List<Filter> filters, SaveOptions options) {
		return choose(owner, title, directory, filename, filters, Mode.SAVE, options);
	}

	private static Selection choose(Window owner, String title, File directory, String filename,
			List<Filter> filters, Mode mode, SaveOptions save) {
		if (owner == null || !owner.isShowing()) {
			return null;
		}
		try {
			Pointer handle = Native.getWindowPointer(owner);
			if (!EventQueue.isDispatchThread()) {
				return show(handle, title, directory, filename, filters, mode, save);
			}
			SecondaryLoop loop = Toolkit.getDefaultToolkit().getSystemEventQueue()
					.createSecondaryLoop();
			FutureTask<Selection> job = new FutureTask<>(
					() -> show(handle, title, directory, filename, filters, mode, save)) {
				@Override
				protected void done() {
					EventQueue.invokeLater(loop::exit);
				}
			};
			Thread worker = new Thread(job, "GeoGebra Windows file dialog");
			worker.setDaemon(true);
			worker.start();
			loop.enter();
			return job.get();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return new Selection(new File[0], 0);
		} catch (ExecutionException | RuntimeException | LinkageError e) {
			Log.debug(e);
			return null;
		}
	}

	private static Selection show(Pointer owner, String title, File directory, String filename,
			List<Filter> filters, Mode mode, SaveOptions save) {
		// COMDLG_FILTERSPEC is a pair of UTF-16 string pointers. Keep all strings alive
		// until the dialog has been released.
		WString[] specs = new WString[filters.size() * 2];
		for (int i = 0; i < filters.size(); i++) {
			specs[2 * i] = new WString(filters.get(i).label());
			specs[2 * i + 1] = new WString(filters.get(i).pattern());
		}
		NativeLibrary ole = NativeLibrary.getInstance("ole32");
		check(function(ole, "CoInitializeEx").invokeInt(
				new Object[] {null, COINIT_APARTMENTTHREADED}));
		try (Memory classId = guid(mode == Mode.SAVE ? FILE_SAVE_DIALOG : FILE_OPEN_DIALOG);
				Memory interfaceId = guid(mode == Mode.SAVE ? IFILE_SAVE_DIALOG : IFILE_OPEN_DIALOG);
				StringArray fileTypes = new StringArray(specs)) {
			PointerByReference pointer = new PointerByReference();
			check(function(ole, "CoCreateInstance").invokeInt(
					new Object[] {classId, null, CLSCTX_INPROC_SERVER, interfaceId, pointer}));
			try (ComObject dialog = new ComObject(pointer.getValue())) {
				setOptions(dialog, mode, save);
				if (mode != Mode.SELECT_FOLDER) {
					check(dialog.call(SET_FILE_TYPES, filters.size(), fileTypes));
					check(dialog.call(SET_FILE_TYPE_INDEX, save == null ? 1 : save.filterIndex() + 1));
				}
				if (save != null) {
					check(dialog.call(SET_DEFAULT_EXTENSION, new WString(save.extension())));
				}
				if (title != null) {
					check(dialog.call(SET_TITLE, new WString(title)));
				}
				File recent = lastDirectory;
				setFolder(dialog, recent != null && recent.isDirectory() ? recent : directory);
				if (filename != null) {
					check(dialog.call(SET_FILE_NAME, new WString(filename)));
				}

				int result = dialog.call(SHOW, owner);
				if (result == CANCELLED) {
					return new Selection(new File[0], 0);
				}
				check(result);
				Selection selection = readSelection(dialog, ole, mode);
				File selected = selection.firstFile();
				if (selected != null) {
					lastDirectory = mode == Mode.SELECT_FOLDER ? selected : selected.getParentFile();
				}
				return selection;
			}
		} finally {
			function(ole, "CoUninitialize").invokeVoid(new Object[0]);
		}
	}

	private static void setOptions(ComObject dialog, Mode mode, SaveOptions save) {
		IntByReference options = new IntByReference();
		check(dialog.call(GET_OPTIONS, options));
		int flags = options.getValue() | FOS_NOCHANGEDIR | FOS_FORCEFILESYSTEM | FOS_PATHMUSTEXIST;
		flags &= ~(FOS_FILEMUSTEXIST | FOS_ALLOWMULTISELECT | FOS_OVERWRITEPROMPT);
		flags |= switch (mode) {
			case OPEN_FILES -> FOS_FILEMUSTEXIST | FOS_ALLOWMULTISELECT;
			case OPEN_FILE -> FOS_FILEMUSTEXIST;
			case SELECT_FOLDER -> FOS_PICKFOLDERS;
			case SAVE -> save.promptOverwrite() ? FOS_OVERWRITEPROMPT : 0;
		};
		check(dialog.call(SET_OPTIONS, flags));
	}

	private static void setFolder(ComObject dialog, File directory) {
		if (directory == null) {
			return;
		}
		NativeLibrary shell = NativeLibrary.getInstance("shell32");
		try (Memory interfaceId = guid(ISHELL_ITEM)) {
			PointerByReference pointer = new PointerByReference();
			int result = function(shell, "SHCreateItemFromParsingName").invokeInt(
					new Object[] {new WString(directory.getAbsolutePath()), null,
							interfaceId, pointer});
			if (result >= 0) {
				try (ComObject folder = new ComObject(pointer.getValue())) {
					// If the folder is unavailable, Windows chooses its default location.
					dialog.call(SET_FOLDER, folder.pointer());
				}
			}
		}
	}

	private static Selection readSelection(ComObject dialog, NativeLibrary ole, Mode mode) {
		IntByReference filter = new IntByReference();
		int filterIndex = 0;
		if (mode != Mode.SELECT_FOLDER) {
			check(dialog.call(GET_FILE_TYPE_INDEX, filter));
			filterIndex = filter.getValue() - 1;
		}
		PointerByReference pointer = new PointerByReference();
		if (mode != Mode.OPEN_FILES) {
			check(dialog.call(GET_RESULT, pointer));
			return new Selection(new File[] {readFile(pointer.getValue(), ole)}, filterIndex);
		}
		check(dialog.call(GET_RESULTS, pointer));
		try (ComObject selection = new ComObject(pointer.getValue())) {
			IntByReference count = new IntByReference();
			check(selection.call(GET_COUNT, count));
			File[] files = new File[count.getValue()];
			for (int i = 0; i < files.length; i++) {
				check(selection.call(GET_ITEM_AT, i, pointer));
				files[i] = readFile(pointer.getValue(), ole);
			}
			return new Selection(files, filterIndex);
		}
	}

	private static File readFile(Pointer shellItem, NativeLibrary ole) {
		try (ComObject item = new ComObject(shellItem)) {
			PointerByReference pointer = new PointerByReference();
			check(item.call(GET_DISPLAY_NAME, SIGDN_FILESYSPATH, pointer));
			Pointer path = pointer.getValue();
			try {
				return new File(path.getWideString(0));
			} finally {
				function(ole, "CoTaskMemFree").invokeVoid(new Object[] {path});
			}
		}
	}

	private static Function function(NativeLibrary library, String name) {
		return library.getFunction(name, Function.ALT_CONVENTION);
	}

	private static Memory guid(UUID uuid) {
		Memory value = new Memory(16);
		long high = uuid.getMostSignificantBits();
		value.setInt(0, (int) (high >>> 32));
		value.setShort(4, (short) (high >>> 16));
		value.setShort(6, (short) high);
		long low = uuid.getLeastSignificantBits();
		for (int i = 0; i < 8; i++) {
			value.setByte(8 + i, (byte) (low >>> (56 - i * 8)));
		}
		return value;
	}

	private static void check(int result) {
		if (result < 0) {
			throw new IllegalStateException("Windows file dialog failed (HRESULT 0x"
					+ Integer.toHexString(result) + ")");
		}
	}

	private record ComObject(Pointer pointer) implements AutoCloseable {
		int call(int slot, Object... arguments) {
			Pointer address = pointer.getPointer(0).getPointer((long) slot * Native.POINTER_SIZE);
			Object[] params = new Object[1 + arguments.length];
			params[0] = pointer;
			System.arraycopy(arguments, 0, params, 1, arguments.length);
			return Function.getFunction(address, Function.ALT_CONVENTION).invokeInt(params);
		}

		@Override
		public void close() {
			call(RELEASE);
		}
	}
}
