#!/usr/bin/env bash
set -euo pipefail
classes=$(mktemp -d)
trap 'rm -rf "$classes"' EXIT
javac -d "$classes" preview-v1/{ProviderRoute,LiveBuffer}.java preview-v1/instrumentation/BufferTest.java
java -cp "$classes" net.streamnova.tv.BufferTest
javac -d "$classes" preview-v1/Maintenance.java preview-v1/tests/MaintenanceTest.java
java -cp "$classes" net.streamnova.tv.MaintenanceTest
