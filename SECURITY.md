# Security policy

This project is in early development. Please report security issues privately
to the repository owner rather than filing public issues with credentials,
private calendar data, or server URLs containing secrets.

Credentials must use the operating system secret store. Do not submit real
calendar exports, tokens, passwords, or personal event data in issues, tests,
screenshots, or CI artifacts.

The CalDAV client must validate TLS by default and must not weaken certificate
checks to make a server connection succeed.
