package com.github.adhamkhwaldeh.androidPermissions.internal;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Version-specific permission names shared by runtime requests and Android Lint. */
public final class PermissionRules {
    public static final int SCOPED_STORAGE = 29;
    public static final int GRANULAR_MEDIA = 33;
    public static final int SELECTED_MEDIA = 34;

    private static final String READ_EXTERNAL_STORAGE = "android.permission.READ_EXTERNAL_STORAGE";
    private static final String WRITE_EXTERNAL_STORAGE = "android.permission.WRITE_EXTERNAL_STORAGE";
    private static final String READ_MEDIA_IMAGES = "android.permission.READ_MEDIA_IMAGES";
    private static final String READ_MEDIA_VIDEO = "android.permission.READ_MEDIA_VIDEO";
    private static final String READ_MEDIA_VISUAL_USER_SELECTED =
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED";

    public enum Kind {
        AccessFile,
        AccessPhotos,
        AccessVideos,
        AccessSelectedMedia;

        public boolean isVisualMedia() {
            return this == AccessFile || this == AccessPhotos || this == AccessVideos;
        }
    }

    private PermissionRules() {}

    public static List<String> resolve(Kind kind, int sdk, int targetSdk, boolean usesLegacyStorage) {
        boolean usesGranularMedia = sdk >= GRANULAR_MEDIA && targetSdk >= GRANULAR_MEDIA;
        switch (kind) {
            case AccessFile:
                if (usesGranularMedia) {
                    return Arrays.asList(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO);
                }
                if (sdk < SCOPED_STORAGE || (usesLegacyStorage && targetSdk < 30)) {
                    return Arrays.asList(READ_EXTERNAL_STORAGE, WRITE_EXTERNAL_STORAGE);
                }
                return Collections.singletonList(READ_EXTERNAL_STORAGE);
            case AccessPhotos:
                return Collections.singletonList(usesGranularMedia ? READ_MEDIA_IMAGES : READ_EXTERNAL_STORAGE);
            case AccessVideos:
                return Collections.singletonList(usesGranularMedia ? READ_MEDIA_VIDEO : READ_EXTERNAL_STORAGE);
            case AccessSelectedMedia:
                if (sdk >= SELECTED_MEDIA && targetSdk >= GRANULAR_MEDIA) {
                    return Collections.singletonList(READ_MEDIA_VISUAL_USER_SELECTED);
                }
                return Collections.emptyList();
            default:
                throw new AssertionError(kind);
        }
    }
}
