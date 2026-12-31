package io.github.byzz2077.wizdroid.core;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** What a block on the map stands for. Decides its colour. */
public enum FileType {
    VIDEO(0xFFE2666A, "mp4 mkv webm mov avi 3gp m4v ts mpg mpeg wmv flv"),
    IMAGE(0xFFE9B44C, "jpg jpeg png gif webp heic heif avif bmp dng raw cr2 nef arw svg tif tiff psd"),
    AUDIO(0xFF55B98A, "mp3 flac ogg opus m4a wav aac wma amr mid midi aiff"),
    DOCUMENT(0xFF6FC3E0, "pdf doc docx xls xlsx ppt pptx odt ods odp txt md epub mobi csv rtf html htm"),
    ARCHIVE(0xFFB08AF0, "zip rar 7z tar gz bz2 xz zst iso cbz cbr"),
    PACKAGE(0xFFA3C65A, "apk apks xapk apkm aab obb"),
    OTHER(0xFF9AA3B2, ""),
    APP_CODE(0xFF4FB0AA, ""),
    APP_DATA(0xFF5B86D6, ""),
    APP_CACHE(0xFFE58B52, ""),
    SYSTEM(0xFF7D8393, ""),
    HIDDEN(0xFF94688D, ""),
    FREE(0xFF26262B, "");

    private static final Map<String, FileType> BY_EXTENSION = new HashMap<>();

    static {
        for (FileType type : values()) {
            for (String extension : type.extensions.split(" ")) {
                if (!extension.isEmpty()) BY_EXTENSION.put(extension, type);
            }
        }
    }

    public final int color;
    private final String extensions;

    FileType(int color, String extensions) {
        this.color = color;
        this.extensions = extensions;
    }

    /** True for the kinds that are made of files which can be listed. */
    public boolean isFile() {
        return ordinal() <= OTHER.ordinal();
    }

    public static FileType ofFileName(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return OTHER;
        FileType type = BY_EXTENSION.get(name.substring(dot + 1).toLowerCase(Locale.ROOT));
        return type == null ? OTHER : type;
    }
}
