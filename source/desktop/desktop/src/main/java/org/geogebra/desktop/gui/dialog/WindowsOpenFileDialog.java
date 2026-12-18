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

/** Calls the Windows Common Item Dialog (IFileOpenDialog). */
public final class WindowsOpenFileDialog {
	private static final int COINIT_APARTMENTTHREADED = 2;
	private static final int CLSCTX_INPROC_SERVER = 1;
	private static final int CANCELLED = 0x800704C7;
	private static final int SIGDN_FILESYSPATH = 0x80058000;
	private static final int FOS_NOCHANGEDIR = 0x8;
	private static final int FOS_FORCEFILESYSTEM = 0x40;
	private static final int FOS_ALLOWMULTISELECT = 0x200;
	private static final int FOS_PATHMUSTEXIST = 0x800;
	private static final int FOS_FILEMUSTEXIST = 0x1000;

	private static final UUID FILE_OPEN_DIALOG =
			UUID.fromString("dc1c5a9c-e88a-4dde-a5a1-60f82a20aef7");
	private static final UUID IFILE_OPEN_DIALOG =
			UUID.fromString("d57c7288-d4ad-4768-be02-9d969532d960");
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
	private static final int GET_RESULTS = 27; // IFileOpenDialog
	private static final int GET_DISPLAY_NAME = 5; // IShellItem
	private static final int GET_COUNT = 7; // IShellItemArray
	private static final int GET_ITEM_AT = 8;

	private WindowsOpenFileDialog() {
	}

	/** A label and a semicolon-delimited Windows file pattern. */
	public record Filter(String label, String pattern) { }

	/** The selection and its zero-based filter index. No files means the user cancelled. */
	public record Selection(File[] files, int filterIndex) { }

	/**
	 * Shows an owned file dialog on a separate COM apartment while Swing processes events.
	 * @param owner the visible top-level window
	 * @param title dialog title
	 * @param directory initial folder, if any
	 * @param filename initial filename, if any
	 * @param filters file types in display order
	 * @return selection, or null if the native dialog is unavailable
	 */
	public static Selection choose(Window owner, String title, File directory, String filename,
			List<Filter> filters) {
		if (owner == null || !owner.isShowing()) {
			return null;
		}
		try {
			Pointer handle = Native.getWindowPointer(owner);
			if (!EventQueue.isDispatchThread()) {
				return show(handle, title, directory, filename, filters);
			}
			SecondaryLoop loop = Toolkit.getDefaultToolkit().getSystemEventQueue()
					.createSecondaryLoop();
			FutureTask<Selection> job = new FutureTask<>(
					() -> show(handle, title, directory, filename, filters)) {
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
			List<Filter> filters) {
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
		try (Memory classId = guid(FILE_OPEN_DIALOG);
				Memory interfaceId = guid(IFILE_OPEN_DIALOG);
				StringArray fileTypes = new StringArray(specs)) {
			PointerByReference pointer = new PointerByReference();
			check(function(ole, "CoCreateInstance").invokeInt(
					new Object[] {classId, null, CLSCTX_INPROC_SERVER, interfaceId, pointer}));
			try (ComObject dialog = new ComObject(pointer.getValue())) {
				IntByReference options = new IntByReference();
				check(dialog.call(GET_OPTIONS, options));
				check(dialog.call(SET_OPTIONS, options.getValue() | FOS_NOCHANGEDIR
						| FOS_FORCEFILESYSTEM | FOS_ALLOWMULTISELECT
						| FOS_PATHMUSTEXIST | FOS_FILEMUSTEXIST));
				check(dialog.call(SET_FILE_TYPES, filters.size(), fileTypes));
				check(dialog.call(SET_FILE_TYPE_INDEX, 1));
				check(dialog.call(SET_TITLE, new WString(title)));
				setFolder(dialog, directory);
				if (filename != null) {
					check(dialog.call(SET_FILE_NAME, new WString(filename)));
				}

				int result = dialog.call(SHOW, owner);
				if (result == CANCELLED) {
					return new Selection(new File[0], 0);
				}
				check(result);
				return readSelection(dialog, ole);
			}
		} finally {
			function(ole, "CoUninitialize").invokeVoid(new Object[0]);
		}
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

	private static Selection readSelection(ComObject dialog, NativeLibrary ole) {
		IntByReference filter = new IntByReference();
		check(dialog.call(GET_FILE_TYPE_INDEX, filter));
		PointerByReference pointer = new PointerByReference();
		check(dialog.call(GET_RESULTS, pointer));
		try (ComObject selection = new ComObject(pointer.getValue())) {
			IntByReference count = new IntByReference();
			check(selection.call(GET_COUNT, count));
			File[] files = new File[count.getValue()];
			for (int i = 0; i < files.length; i++) {
				check(selection.call(GET_ITEM_AT, i, pointer));
				try (ComObject item = new ComObject(pointer.getValue())) {
					check(item.call(GET_DISPLAY_NAME, SIGDN_FILESYSPATH, pointer));
					Pointer path = pointer.getValue();
					try {
						files[i] = new File(path.getWideString(0));
					} finally {
						function(ole, "CoTaskMemFree").invokeVoid(new Object[] {path});
					}
				}
			}
			return new Selection(files, filter.getValue() - 1);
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
