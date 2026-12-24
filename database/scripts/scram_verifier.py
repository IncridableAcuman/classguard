#!/usr/bin/env python3
"""Prints the SCRAM-SHA-256 verifier of a password read from standard input (P3-6 P-A).

PostgreSQL stores a password given in this form as it is, so the plain password never reaches the database,
its logs or a command line (the verifier is written only to standard output, into a pipe).
One trailing line end is removed, as the server does with secret files (D-105).
Only ASCII passwords are accepted (no SASLprep is applied).
"""
import base64
import hashlib
import hmac
import os
import sys

ITERATIONS = 4096


def verifier(password: bytes) -> str:
    salt = os.urandom(16)
    salted = hashlib.pbkdf2_hmac("sha256", password, salt, ITERATIONS)
    client_key = hmac.new(salted, b"Client Key", "sha256").digest()
    stored_key = hashlib.sha256(client_key).digest()
    server_key = hmac.new(salted, b"Server Key", "sha256").digest()
    b64 = lambda b: base64.b64encode(b).decode("ascii")
    return f"SCRAM-SHA-256${ITERATIONS}:{b64(salt)}${b64(stored_key)}:{b64(server_key)}"


def main() -> int:
    data = sys.stdin.buffer.read(4097)
    if data.endswith(b"\n"):
        data = data[:-1]
        if data.endswith(b"\r"):
            data = data[:-1]
    if not data or len(data) > 4096 or not data.isascii() or b"'" in data:
        print("password: empty, too long, not ASCII, or contains a quote", file=sys.stderr)
        return 1
    sys.stdout.write(verifier(data))
    return 0


if __name__ == "__main__":
    sys.exit(main())
