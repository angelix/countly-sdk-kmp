// Fixed certificates the pinning tests check servers against: a root, a server certificate it issued for
// "localhost", and a reissue of that server certificate with the same key, each as base64 DER, plus the server's
// public key as its SubjectPublicKeyInfo DER, which openssl read out of the server certificate. All hold P-256 keys;
// the root and the server certificate are valid from 2026-01-01 to 2027-12-31, the reissue from 2026-06-01 to
// 2028-05-30.
package ly.count.kmp.sdk

import kotlin.io.encoding.Base64

internal object TestCertificates {
    /** A root, "CN=Countly KMP Test Root", that issued [SERVER] and [SERVER_REISSUED]. */
    const val ROOT: String =
        "MIIBhDCCASqgAwIBAgIUT4+ZbFl/4AH4Gw+Ozfp9fBKlMugwCgYIKoZIzj0EAwIwIDEeMBwGA1UEAwwVQ291bnRseSBLTVAgVGVzdCBSb290MB4XDTI2MDEwMTAwMDAwMFoXDTI3" +
            "MTIzMTAwMDAwMFowIDEeMBwGA1UEAwwVQ291bnRseSBLTVAgVGVzdCBSb290MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEvZRSsmWfzztMFsBx5gCxPlQ5m6s5fPXEoxz89UGJ" +
            "Qt00LX8Mzcz3WvoV8ORpBEACVtIfI5XZpibFdhPCRY7K+6NCMEAwHQYDVR0OBBYEFBeIrEjlrEqHPNZEGrtuUy5Dk5YXMA8GA1UdEwEB/wQFMAMBAf8wDgYDVR0PAQH/BAQDAgEG" +
            "MAoGCCqGSM49BAMCA0gAMEUCIAZi53mWckXs3oh+BrXIUDFe3NIcMTRy0z+3U3ujU6NxAiEAm2MjqwbH5WwibK8+lo5moRGTPjgQbBCNV2px9IK091o="

    /** The server certificate for "localhost", serial 2, issued by [ROOT]. */
    const val SERVER: String =
        "MIIBbjCCARSgAwIBAgIBAjAKBggqhkjOPQQDAjAgMR4wHAYDVQQDDBVDb3VudGx5IEtNUCBUZXN0IFJvb3QwHhcNMjYwMTAxMDAwMDAwWhcNMjcxMjMxMDAwMDAwWjAUMRIwEAYD" +
            "VQQDDAlsb2NhbGhvc3QwWTATBgcqhkjOPQIBBggqhkjOPQMBBwNCAARndbu0VsWwgOW1NWHNVhWuxC8ymg07L+JD9EFowzRa275yQzZMDIkSDc3l6axrjMZ+QkUQ71zCA4u7W9cF" +
            "HwX9o0swSTAUBgNVHREEDTALgglsb2NhbGhvc3QwEwYDVR0lBAwwCgYIKwYBBQUHAwEwDAYDVR0TAQH/BAIwADAOBgNVHQ8BAf8EBAMCB4AwCgYIKoZIzj0EAwIDSAAwRQIhAMFf" +
            "+DAZHSCXoJenXE8HOzbqfXNPpM0INv8PR+GrnXjgAiAVAaR3dBqQ9ls/Wk7Zn2/4LCANSwTcznNS9ch93OF6AA=="

    /** [SERVER] issued again, serial 3, for the same key: another certificate carrying the same public key. */
    const val SERVER_REISSUED: String =
        "MIIBbjCCARSgAwIBAgIBAzAKBggqhkjOPQQDAjAgMR4wHAYDVQQDDBVDb3VudGx5IEtNUCBUZXN0IFJvb3QwHhcNMjYwNjAxMDAwMDAwWhcNMjgwNTMwMDAwMDAwWjAUMRIwEAYD" +
            "VQQDDAlsb2NhbGhvc3QwWTATBgcqhkjOPQIBBggqhkjOPQMBBwNCAARndbu0VsWwgOW1NWHNVhWuxC8ymg07L+JD9EFowzRa275yQzZMDIkSDc3l6axrjMZ+QkUQ71zCA4u7W9cF" +
            "HwX9o0swSTAUBgNVHREEDTALgglsb2NhbGhvc3QwEwYDVR0lBAwwCgYIKwYBBQUHAwEwDAYDVR0TAQH/BAIwADAOBgNVHQ8BAf8EBAMCB4AwCgYIKoZIzj0EAwIDSAAwRQIgVt1z" +
            "y79gfPN/Yt0UKqypdRj4IgkS1X67HncVBNL34ukCIQCSX6401uOo3zXe5u8sTiq3g2xJx/QGgcwLWfexXQMhDw=="

    /** The public key of [SERVER] and [SERVER_REISSUED], as SubjectPublicKeyInfo DER. */
    const val SERVER_PUBLIC_KEY: String =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEZ3W7tFbFsIDltTVhzVYVrsQvMpoNOy/iQ/RBaMM0Wtu+ckM2TAyJEg3N5emsa4zGfkJFEO9cwgOLu1vXBR8F/Q=="

    /** The DER bytes of one of these base64 constants. */
    fun der(base64: String): ByteArray = Base64.Default.decode(base64)
}
