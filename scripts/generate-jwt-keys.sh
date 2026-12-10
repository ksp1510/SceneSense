#!/usr/bin/env bash
# Generates an ES256 (P-256) key pair for JWT_PRIVATE_KEY / JWT_PUBLIC_KEY.
# Output goes to ./secrets/ (git-ignored). Store the values in AWS Secrets Manager for
# staging and production; never commit them.
set -euo pipefail
dir="${1:-secrets}"
mkdir -p "$dir"
umask 077
# genpkey writes PKCS#8 ("BEGIN PRIVATE KEY"), the format the API expects.
openssl genpkey -algorithm EC -pkeyopt ec_paramgen_curve:P-256 -out "$dir/jwt-private.pem"
openssl pkey -in "$dir/jwt-private.pem" -pubout -out "$dir/jwt-public.pem"
echo "Wrote $dir/jwt-private.pem and $dir/jwt-public.pem"
