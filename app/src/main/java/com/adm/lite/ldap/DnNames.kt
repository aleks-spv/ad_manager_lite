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

import com.unboundid.ldap.sdk.DN
import com.unboundid.ldap.sdk.LDAPException

/**
 * Leaf name of [dn]: `CN=Sales\\, East,OU=Groups,DC=corp` → `Sales, East`.
 * Falls back to the raw string when it is not a valid DN.
 */
fun cnFromDn(dn: String): String = try {
    DN(dn).rdn?.attributeValues?.firstOrNull() ?: dn
} catch (e: LDAPException) {
    dn
}

/** Where the object lives: `CN=Sales,OU=Groups,DC=corp` → `OU=Groups,DC=corp`. */
fun parentDn(dn: String): String = try {
    DN(dn).parentString.orEmpty()
} catch (e: LDAPException) {
    ""
}
