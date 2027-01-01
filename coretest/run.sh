#!/bin/sh
# Compile the app's core (pure Kotlin) + this test with the Kotlin compiler that ships inside Gradle, then run it.
set -e
L=/opt/gradle/lib
CP=$L/kotlin-stdlib-2.0.21.jar:$L/kotlinx-coroutines-core-jvm-1.6.4.jar:$L/kotlinx-serialization-core-jvm-1.6.2.jar:$L/kotlinx-serialization-json-jvm-1.6.2.jar:$L/annotations-24.0.1.jar
KC=$L/kotlin-compiler-embeddable-2.0.21.jar:$L/kotlin-stdlib-2.0.21.jar:$L/kotlin-reflect-2.0.21.jar:$L/kotlin-daemon-embeddable-2.0.21.jar:$L/trove4j-1.0.20200330.jar:$L/kotlinx-coroutines-core-jvm-1.6.4.jar:$L/annotations-24.0.1.jar
D=$(dirname "$0"); OUT=/tmp/coretest-out; rm -rf $OUT; mkdir -p $OUT
java -cp $KC org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -cp $CP -jvm-target 17 -d $OUT $D/../app/src/main/java/app/xoolo/arcade/core/*.kt $D/CoreTest.kt $D/FetchTest.kt 2>&1 | grep -v "^warning" || true
java -cp $OUT:$CP FetchTestKt
java -cp $OUT:$CP CoreTestKt
