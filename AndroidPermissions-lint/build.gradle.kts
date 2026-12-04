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

val androidSdkClasspath = evaluationDependsOn(":AndroidPermissions")
    .extra["androidSdkClasspath"]

dependencies {
    // PermissionRules uses Android constants that javac inlines into the lint jar.
    compileOnly(files(androidSdkClasspath))
    compileOnly(libs.android.lint.api)
}
