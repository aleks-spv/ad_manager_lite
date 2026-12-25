/*
 * Copyright 2026 Alexandr
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.adm.lite.ldap

import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Base64

/**
 * Reads one or more certificates from a PEM bundle or a binary DER (`.cer`) file.
 *
 * @throws CertificateException when [bytes] hold no certificate
 */
fun parseCertificates(bytes: ByteArray): List<X509Certificate> {
    val certs = CertificateFactory.getInstance("X.509")
        .generateCertificates(bytes.inputStream())
        .filterIsInstance<X509Certificate>()
    if (certs.isEmpty()) throw CertificateException("No certificate found")
    return certs
}

fun List<X509Certificate>.toPem(): String = joinToString("\n") { cert ->
    val body = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(cert.encoded)
    "-----BEGIN CERTIFICATE-----\n$body\n-----END CERTIFICATE-----"
}
