#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
out=/tmp/opencode/parity
mkdir -p "$out/env/tests"
unset CALDAV_LIVE_URL CALDAV_LIVE_USER CALDAV_LIVE_PASSWORD
export CALENDULA_CALDAV_URL=http://127.0.0.1:5299/
cat >"$out/parity.gradle" <<'EOF'
gradle.projectsEvaluated {
    allprojects {
        tasks.withType(Test).configureEach {
            systemProperty "user.home", "/tmp/opencode/parity/env/tests"
            systemProperty "java.util.prefs.userRoot", "/tmp/opencode/parity/env/tests"
        }
    }
    def desktop = rootProject.project(':desktop')
    desktop.tasks.register('parityClasspath') {
        dependsOn desktop.tasks.named('classes'), rootProject.project(':core').tasks.named('jar')
        doLast {
            new File('/tmp/opencode/parity/classpath').text = desktop.sourceSets.main.runtimeClasspath.asPath
        }
    }
}
EOF
./gradlew -I "$out/parity.gradle" "$@" :desktop:parityClasspath
