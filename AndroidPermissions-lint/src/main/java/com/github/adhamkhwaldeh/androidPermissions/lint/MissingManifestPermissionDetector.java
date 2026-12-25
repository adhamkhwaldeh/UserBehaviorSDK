package com.github.adhamkhwaldeh.androidPermissions.lint;

import static com.android.SdkConstants.ANDROID_URI;

import com.android.tools.lint.detector.api.ApiConstraint;
import com.android.tools.lint.detector.api.Category;
import com.android.tools.lint.detector.api.Detector;
import com.android.tools.lint.detector.api.Implementation;
import com.android.tools.lint.detector.api.Issue;
import com.android.tools.lint.detector.api.JavaContext;
import com.android.tools.lint.detector.api.Project;
import com.android.tools.lint.detector.api.Scope;
import com.android.tools.lint.detector.api.Severity;
import com.android.tools.lint.detector.api.UastLintUtils;
import com.android.tools.lint.detector.api.VersionChecks;
import com.github.adhamkhwaldeh.androidPermissions.internal.PermissionRules;
import com.github.adhamkhwaldeh.androidPermissions.internal.PermissionRules.Kind;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiType;
import com.intellij.psi.PsiVariable;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.jetbrains.uast.UCallExpression;
import org.jetbrains.uast.UExpression;
import org.jetbrains.uast.UParenthesizedExpression;
import org.jetbrains.uast.UResolvable;
import org.jetbrains.uast.UVariable;
import org.jetbrains.uast.UastFacade;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

public final class MissingManifestPermissionDetector extends Detector implements Detector.UastScanner {
    static final Issue ISSUE = Issue.create(
            "SdkMissingManifestPermission",
            "Permission request is missing a manifest declaration",
            "UserBehaviorSDK checks the app's manifest before launching a permission request. "
                    + "Declare the permissions needed on each Android version where the request can run.",
            Category.CORRECTNESS,
            6,
            Severity.WARNING,
            new Implementation(MissingManifestPermissionDetector.class, Scope.JAVA_FILE_SCOPE));

    private static final String MANAGER =
            "com.github.adhamkhwaldeh.androidPermissions.managers.IPermissionManager";
    private static final String PERMISSION =
            "com.github.adhamkhwaldeh.androidPermissions.models.AndroidPermission.";

    @Override
    public List<String> getApplicableMethodNames() {
        return List.of("requestPermission", "requestPermissions");
    }

    @Override
    public void visitMethodCall(JavaContext context, UCallExpression call, PsiMethod method) {
        PsiClass owner = method.getContainingClass();
        if (owner == null || !MANAGER.equals(owner.getQualifiedName())) return;

        Project app = context.getProject();
        if (app.isLibrary()) return;
        var mergedManifest = app.getMergedManifest();
        if (mergedManifest == null) return;

        Set<Kind> permissions = EnumSet.noneOf(Kind.class);
        collectPermissions(call.getArgumentForParameter(0), permissions, 0);
        if (permissions.isEmpty() || permissions.contains(Kind.ReadPrivilegedPhoneState)) return;

        Element manifest = mergedManifest.getDocumentElement();
        if (manifest == null) return;

        int minSdk = Math.max(24, app.getMinSdk());
        int maxSdk = Integer.MAX_VALUE;
        ApiConstraint guard = VersionChecks.getOuterVersionCheckConstraint(context, call);
        if (guard != null && guard != ApiConstraint.UNKNOWN) {
            if (guard.isEmpty()) return;
            minSdk = Math.max(minSdk, guard.fromInclusive());
            if (guard.toExclusive() > 0) maxSdk = guard.toExclusive() - 1;
        }

        Map<String, Integer> declarations = new LinkedHashMap<>();
        for (Node node = manifest.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (!(node instanceof Element element)) continue;
            switch (element.getTagName()) {
                case "uses-permission", "uses-permission-sdk-23" -> {
                    String name = element.getAttributeNS(ANDROID_URI, "name");
                    if (!name.isEmpty()) declarations.merge(name, maxSdk(element), Math::max);
                }
                case "uses-sdk" -> maxSdk = Math.min(maxSdk, maxSdk(element));
                default -> { }
            }
        }
        Map<String, Integer> missing = missingPermissions(
                permissions, declarations, minSdk, maxSdk, app.getTargetSdk(), usesLegacyStorage(manifest, app));
        if (!missing.isEmpty()) {
            String details = String.join(", ", missing.entrySet().stream()
                    .map(entry -> entry.getKey() + " (API " + entry.getValue() + ")")
                    .toList());
            context.report(ISSUE, call, context.getNameLocation(call),
                    "Missing manifest permission declarations: " + details);
        }
    }

    private static Map<String, Integer> missingPermissions(
            Set<Kind> permissions, Map<String, Integer> declarations,
            int minSdk, int maxSdk, int targetSdk, boolean usesLegacyStorage) {
        // Check the start of each range where either the runtime mapping or a declaration changes.
        Set<Integer> levels = new TreeSet<>(List.of(
                minSdk, PermissionRules.SCOPED_STORAGE, PermissionRules.ALL_FILES_ACCESS,
                PermissionRules.GRANULAR_MEDIA, PermissionRules.SELECTED_MEDIA));
        for (int limit : declarations.values()) {
            if (limit < Integer.MAX_VALUE) levels.add(limit + 1);
        }
        if (permissions.stream().anyMatch(Kind::isVisualMedia)) permissions.add(Kind.AccessSelectedMedia);
        Map<String, Integer> missing = new LinkedHashMap<>();
        for (int sdk : levels) {
            if (sdk < minSdk || sdk > maxSdk) continue;
            for (Kind permission : permissions) {
                for (String name : PermissionRules.resolve(permission, sdk, targetSdk, usesLegacyStorage)) {
                    if (declarations.getOrDefault(name, 0) < sdk) missing.putIfAbsent(name, sdk);
                }
            }
        }
        return missing;
    }

    private static int maxSdk(Element element) {
        String value = element.getAttributeNS(ANDROID_URI, "maxSdkVersion");
        try {
            return value.isEmpty() ? Integer.MAX_VALUE : Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return Integer.MAX_VALUE;
        }
    }

    private static boolean usesLegacyStorage(Element manifest, Project app) {
        if (app.getTargetSdk() >= 30) return false;
        Node application = manifest.getElementsByTagName("application").item(0);
        String setting = application instanceof Element element
                ? element.getAttributeNS(ANDROID_URI, "requestLegacyExternalStorage") : "";
        return "true".equals(setting) || (setting.isEmpty() && app.getTargetSdk() < 29);
    }

    private static void collectPermissions(UExpression expression, Set<Kind> permissions, int depth) {
        if (expression == null || depth == 12) return;

        PsiType type = expression.getExpressionType();
        if (type != null && type.getCanonicalText().startsWith(PERMISSION)) {
            String name = type.getCanonicalText().substring(PERMISSION.length());
            for (Kind kind : Kind.values()) {
                if (kind.name().equals(name)) {
                    permissions.add(kind);
                    return;
                }
            }
        }

        if (expression instanceof UParenthesizedExpression parenthesized) {
            collectPermissions(parenthesized.getExpression(), permissions, depth + 1);
        } else if (expression instanceof UCallExpression list && isCollectionFactory(list.resolve())) {
            for (UExpression item : list.getValueArguments()) {
                collectPermissions(item, permissions, depth + 1);
            }
        } else if (expression instanceof UResolvable reference) {
            PsiElement element = reference.resolve();
            if (element instanceof PsiVariable variable) {
                collectPermissions(UastLintUtils.findLastAssignment(variable, expression), permissions, depth + 1);
            } else if (element != null && UastFacade.INSTANCE.convertElementWithParent(
                    element.getNavigationElement(), UVariable.class) instanceof UVariable variable) {
                collectPermissions(variable.getUastInitializer(), permissions, depth + 1);
            }
        }
    }

    private static boolean isCollectionFactory(PsiMethod method) {
        if (method == null || method.getContainingClass() == null) return false;
        String owner = method.getContainingClass().getQualifiedName();
        if (owner == null) return false;
        String name = method.getName();
        return (owner.startsWith("kotlin.collections.") && ("listOf".equals(name) || "setOf".equals(name)))
                || (("java.util.List".equals(owner) || "java.util.Set".equals(owner)) && "of".equals(name))
                || ("java.util.Arrays".equals(owner) && "asList".equals(name));
    }
}
