# Security

Life Track stores everything on the device and has no internet permission, so there is
no server or account to attack. Issues that still matter include anything that exposes
data past the app lock, weakens backup encryption, or lets another app read the data.

## Reporting a problem

Please do not open a public issue for a security problem. Use GitHub's
**Security → Report a vulnerability** on this repository instead, and include the app
version, your Android version and the steps to reproduce it.

## What to know as a user

- The database on the phone is not encrypted; it is protected by Android's app sandbox.
- A backup made without a password is a plain database file. Anyone who gets the file
  can read it, so set a backup password if the file leaves your phone.
- A forgotten backup password cannot be recovered.
