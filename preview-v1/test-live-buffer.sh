#!/usr/bin/env bash
set -euo pipefail
classes=$(mktemp -d)
trap 'rm -rf "$classes"' EXIT
javac -d "$classes" preview-v1/{ProviderRoute,LiveBuffer}.java preview-v1/instrumentation/BufferTest.java
java -cp "$classes" net.streamnova.tv.BufferTest
