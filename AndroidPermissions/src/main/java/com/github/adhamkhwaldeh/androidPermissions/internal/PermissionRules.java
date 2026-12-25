package com.github.adhamkhwaldeh.androidPermissions.internal;

import static android.Manifest.permission.ACCESS_COARSE_LOCATION;
import static android.Manifest.permission.ACCESS_FINE_LOCATION;
import static android.Manifest.permission.CALL_PHONE;
import static android.Manifest.permission.CAMERA;
import static android.Manifest.permission.MANAGE_EXTERNAL_STORAGE;
import static android.Manifest.permission.POST_NOTIFICATIONS;
import static android.Manifest.permission.READ_CONTACTS;
import static android.Manifest.permission.READ_EXTERNAL_STORAGE;
import static android.Manifest.permission.READ_MEDIA_AUDIO;
import static android.Manifest.permission.READ_MEDIA_IMAGES;
import static android.Manifest.permission.READ_MEDIA_VIDEO;
import static android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED;
import static android.Manifest.permission.READ_PHONE_STATE;
import static android.Manifest.permission.SYSTEM_ALERT_WINDOW;
import static android.Manifest.permission.WRITE_CONTACTS;
import static android.Manifest.permission.WRITE_EXTERNAL_STORAGE;
import static android.os.Build.VERSION_CODES.TIRAMISU;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Version-specific permission names shared by runtime requests and Android Lint. */
public final class PermissionRules {
    public static final int SCOPED_STORAGE = 29;
    public static final int ALL_FILES_ACCESS = 30;
    public static final int GRANULAR_MEDIA = TIRAMISU;
    public static final int SELECTED_MEDIA = 34;

    // The privileged permission is not exposed as a constant in the public Android SDK.
    public static final String READ_PRIVILEGED_PHONE_STATE = "android.permission.READ_PRIVILEGED_PHONE_STATE";

    public enum Kind {
        AccessFile,
        AccessPhotos,
        AccessVideos,
        AccessSelectedMedia,
        AccessAudio,
        WriteContacts,
        CallPhone,
        Camera,
        DrawOverlays,
        ReadContacts,
        AccessLocation,
        AccessPreciseLocation,
        ReadPhoneState,
        ReadPrivilegedPhoneState,
        BackgroundServiceStart,
        PostNotifications,
        DIRECTORY;

        public boolean isVisualMedia() {
            return this == AccessFile || this == AccessPhotos || this == AccessVideos;
        }
    }

    private PermissionRules() {}

    public static List<String> resolve(Kind kind, int sdk, int targetSdk, boolean usesLegacyStorage) {
        boolean usesGranularMedia = sdk >= GRANULAR_MEDIA && targetSdk >= GRANULAR_MEDIA;
        switch (kind) {
            case DIRECTORY:
                return Collections.singletonList(sdk >= ALL_FILES_ACCESS ? MANAGE_EXTERNAL_STORAGE : READ_EXTERNAL_STORAGE);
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
            case AccessAudio:
                return Collections.singletonList(usesGranularMedia ? READ_MEDIA_AUDIO : READ_EXTERNAL_STORAGE);
            case AccessSelectedMedia:
                if (sdk >= SELECTED_MEDIA && targetSdk >= GRANULAR_MEDIA) {
                    return Collections.singletonList(READ_MEDIA_VISUAL_USER_SELECTED);
                }
                return Collections.emptyList();
            case ReadContacts:
                return Collections.singletonList(READ_CONTACTS);
            case AccessLocation:
                return Collections.singletonList(ACCESS_COARSE_LOCATION);
            case AccessPreciseLocation:
                return Arrays.asList(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION);
            case ReadPhoneState:
                return Collections.singletonList(READ_PHONE_STATE);
            case ReadPrivilegedPhoneState:
                return Collections.singletonList(READ_PRIVILEGED_PHONE_STATE);
            case BackgroundServiceStart:
                return Collections.emptyList();
            case PostNotifications:
                return sdk >= TIRAMISU ? Collections.singletonList(POST_NOTIFICATIONS) : Collections.emptyList();
            case WriteContacts:
                return Collections.singletonList(WRITE_CONTACTS);
            case CallPhone:
                return Collections.singletonList(CALL_PHONE);
            case Camera:
                return Collections.singletonList(CAMERA);
            case DrawOverlays:
                return Collections.singletonList(SYSTEM_ALERT_WINDOW);
            default:
                throw new AssertionError(kind);
        }
    }
}
