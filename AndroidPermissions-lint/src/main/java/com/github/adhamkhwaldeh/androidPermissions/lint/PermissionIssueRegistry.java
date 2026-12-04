package com.github.adhamkhwaldeh.androidPermissions.lint;

import static com.android.tools.lint.detector.api.ApiKt.CURRENT_API;

import com.android.tools.lint.client.api.IssueRegistry;
import com.android.tools.lint.client.api.Vendor;
import com.android.tools.lint.detector.api.Issue;
import java.util.List;

public final class PermissionIssueRegistry extends IssueRegistry {
    @Override
    public int getApi() {
        return CURRENT_API;
    }

    @Override
    public Vendor getVendor() {
        return new Vendor(
                "UserBehaviorSDK",
                "com.github.adhamkhwaldeh.userBehaviorSDK",
                "https://github.com/adhamkhwaldeh/UserBehaviorSDK/issues",
                null);
    }

    @Override
    public List<Issue> getIssues() {
        return List.of(MissingManifestPermissionDetector.ISSUE);
    }
}
