# Corporate CA certificates

Any `.pem` file in this directory is imported into the Java truststore of the Docker
**build** stage, so Maven can download dependencies through TLS-intercepting proxies
(Zscaler & friends). The runtime image is not affected.

`corporate-ca.pem` was exported from the macOS system keychain with:

```bash
security find-certificate -a -p -c Zscaler /Library/Keychains/System.keychain > certs/corporate-ca.pem
```

On a network without TLS interception this directory can be left empty.
