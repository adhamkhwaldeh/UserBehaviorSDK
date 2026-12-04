plugins {
    `java-library`
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17))
}

sourceSets.main {
    java.srcDir("../AndroidPermissions/src/main/java")
    java.include("**/lint/*.java", "**/internal/PermissionRules.java")
}

dependencies {
    compileOnly(libs.android.lint.api)
}
