#!/usr/bin/env python3
"""Generate a throw-away Gradle build for the CodeAssist project, CI only.

Gitstack is developed in CodeAssist, which describes the module in app/module.toml and
does not keep Gradle files in the repository. The release workflow calls this script so
the signed APK can be built on a GitHub runner with the same namespace, SDK levels and
dependencies, without adding anything to the app or to version control.

Environment variables read:
  VERSION_NAME  versionName stamped into the APK (e.g. 1.2.0)
  VERSION_CODE  integer versionCode stamped into the APK
Signing values are read by Gradle itself at build time:
  KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD
"""
import os
import sys
import tomllib
from pathlib import Path

AGP_VERSION = "8.13.2"
KOTLIN_VERSION = "2.3.21"

# lifecycle-*-compose 2.11.x needs AGP 9.1+ and compileSdk 37, which fails the AAR metadata
# check on AGP 8.13 / compileSdk 36. The app only uses viewModel(), AndroidViewModel and
# viewModelScope, so CI builds those two artifacts at the last release that AGP 8.13 accepts.
LIFECYCLE_COMPOSE_VERSION = "2.10.0"

# Bare names used by CodeAssist that need a Maven group.
BARE_COORDINATES = {
    "kotlin-stdlib": "org.jetbrains.kotlin:kotlin-stdlib",
    # module.toml lists BiVeS-statsgenerator only because it pulls in JGit 3.7.0
    # (which GitManager.kt imports) transitively. On a Gradle runner that drags in
    # clashing duplicates (commons-logging vs jcl-over-slf4j, log4j, junit, xerces)
    # and fails the duplicate-class check, so depend on JGit directly instead.
    "de.uni-rostock.sbi:BiVeS-statsgenerator:0.6.1":
        "org.eclipse.jgit:org.eclipse.jgit:3.7.0.201502260915-r",
}


def kts_str(value: str) -> str:
    return '"' + value.replace("\\", "\\\\").replace('"', '\\"') + '"'


def main() -> int:
    root = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
    module_file = root / "app" / "module.toml"
    if not module_file.is_file():
        print(f"error: {module_file} not found", file=sys.stderr)
        return 1

    config = tomllib.loads(module_file.read_text(encoding="utf-8"))
    android = config["android"]
    namespace = android["namespace"]
    compile_sdk = int(android["compileSdk"])
    min_sdk = int(android["minSdk"])
    target_sdk = int(android["targetSdk"])
    compose = bool(android.get("compose", False))
    version_name = os.environ.get("VERSION_NAME") or android.get("versionName", "1.0")
    version_code = int(os.environ.get("VERSION_CODE") or android.get("versionCode", 1))

    release = next(
        (b for b in android.get("buildTypes", []) if b.get("name") == "release"), {}
    )
    minify = bool(release.get("minifyEnabled", False))
    shrink = bool(release.get("shrinkResources", False))

    dependencies = []
    for dep in config.get("dependencies", {}).get("implementation", []):
        dependencies.append(BARE_COORDINATES.get(dep, dep))

    plugins_root = [
        f'    id("com.android.application") version "{AGP_VERSION}" apply false',
        f'    id("org.jetbrains.kotlin.android") version "{KOTLIN_VERSION}" apply false',
    ]
    if compose:
        plugins_root.append(
            f'    id("org.jetbrains.kotlin.plugin.compose") version "{KOTLIN_VERSION}" apply false'
        )

    (root / "settings.gradle.kts").write_text(
        "pluginManagement {\n"
        "    repositories {\n"
        "        google()\n"
        "        mavenCentral()\n"
        "        gradlePluginPortal()\n"
        "    }\n"
        "}\n"
        "dependencyResolutionManagement {\n"
        "    repositories {\n"
        "        google()\n"
        "        mavenCentral()\n"
        "    }\n"
        "}\n"
        'rootProject.name = "Gitstack"\n'
        'include(":app")\n',
        encoding="utf-8",
    )

    (root / "build.gradle.kts").write_text(
        "plugins {\n" + "\n".join(plugins_root) + "\n}\n", encoding="utf-8"
    )

    (root / "gradle.properties").write_text(
        "org.gradle.jvmargs=-Xmx4g -Dfile.encoding=UTF-8\n"
        "org.gradle.caching=true\n"
        "android.useAndroidX=true\n"
        "android.nonTransitiveRClass=true\n",
        encoding="utf-8",
    )

    app_plugins = [
        '    id("com.android.application")',
        '    id("org.jetbrains.kotlin.android")',
    ]
    if compose:
        app_plugins.append('    id("org.jetbrains.kotlin.plugin.compose")')

    deps = "\n".join(f"    implementation({kts_str(d)})" for d in dependencies)

    app_build = f"""import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {{
{chr(10).join(app_plugins)}
}}

val keystorePath: String? = System.getenv("KEYSTORE_PATH")

android {{
    namespace = {kts_str(namespace)}
    compileSdk = {compile_sdk}

    defaultConfig {{
        applicationId = {kts_str(namespace)}
        minSdk = {min_sdk}
        targetSdk = {target_sdk}
        versionCode = {version_code}
        versionName = {kts_str(version_name)}
    }}

    signingConfigs {{
        create("release") {{
            if (keystorePath != null) {{
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }}
        }}
    }}

    buildTypes {{
        release {{
            isMinifyEnabled = {str(minify).lower()}
            isShrinkResources = {str(shrink).lower()}
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }}
    }}

    buildFeatures {{
        compose = {str(compose).lower()}
    }}

    compileOptions {{
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }}

    packaging {{
        resources {{
            excludes += setOf(
                "/META-INF/{{AL2.0,LGPL2.1}}",
                "META-INF/DEPENDENCIES",
                "META-INF/INDEX.LIST",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/ECLIPSE_*",
            )
        }}
    }}

    lint {{
        abortOnError = false
        checkReleaseBuilds = false
    }}
}}

kotlin {{
    compilerOptions {{
        jvmTarget.set(JvmTarget.JVM_11)
    }}
}}

configurations.all {{
    resolutionStrategy.eachDependency {{
        if (requested.group == "androidx.lifecycle" &&
            (requested.name.startsWith("lifecycle-runtime-compose") ||
                requested.name.startsWith("lifecycle-viewmodel-compose"))
        ) {{
            useVersion({kts_str(LIFECYCLE_COMPOSE_VERSION)})
        }}
    }}
}}

dependencies {{
{deps}
}}
"""
    (root / "app" / "build.gradle.kts").write_text(app_build, encoding="utf-8")

    print(
        f"Generated Gradle build for {namespace} "
        f"(versionName={version_name}, versionCode={version_code}, "
        f"{len(dependencies)} dependencies)"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
