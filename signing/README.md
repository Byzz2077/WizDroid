# Preview signing key

`preview.keystore` signs the builds of this repository when no private key is configured. It is
public, and so is its password (`android`). It exists so that every build carries the same signature
and can be installed over the previous one.

Because anyone can use it, it proves nothing about who made an APK. Only install builds from the
releases page of this repository, or build the app yourself.

To sign with a private key, set these variables for the build. The app then uses that key instead:

| Variable | Meaning |
| --- | --- |
| `SIGNING_KEYSTORE` | Path of the keystore |
| `SIGNING_PASSWORD` | Password of the keystore and the key |
| `SIGNING_KEY_ALIAS` | Alias of the key |

Android refuses to update an app whose signature has changed, so switching keys means uninstalling
the app once.
