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

package com.adm.lite.ldap.ops

import com.adm.lite.ldap.LdapErrorMapper
import com.adm.lite.ldap.LdapExecutor
import com.adm.lite.model.AdError
import com.unboundid.ldap.sdk.LDAPException
import com.unboundid.ldap.sdk.Modification
import com.unboundid.ldap.sdk.ModificationType
import com.unboundid.ldap.sdk.ModifyRequest
import com.unboundid.ldap.sdk.ResultCode
import kotlinx.coroutines.CancellationException

/**
 * Implementation of [ModifyGroupsUseCase] using UnboundID LDAP SDK.
 *
 * Group membership is edited via the `member` attribute on group objects (forward link),
 * NOT on the `memberOf` multi-value attribute of the user entry. Active Directory maintains
 * the reverse link automatically from the directory service.
 *
 * For each group in [addGroupDns], a single [Modification] of type ADD is issued:
 * `member` ← [userDn].
 *
 * For each group in [removeGroupDns], a single [Modification] of type DELETE is issued:
 * `member` ← [userDn].
 *
 * Additions are processed before removals. Each DN is modified with a separate
 * [ModifyRequest] — no transaction is used. A group that is rejected does not stop the
 * others; only a lost connection does. The returned [ModifyGroupsResult] reports:
 * - [ModifyGroupsResult.appliedDns] — DNs that were successfully modified;
 * - [ModifyGroupsResult.failures] — pairs of (DN, error) for DNs that could not be modified.
 *
 * A [Result.success] result always contains a complete [ModifyGroupsResult]; callers should
 * inspect both [ModifyGroupsResult.appliedDns] and [ModifyGroupsResult.failures] to determine
 * whether the operation was fully successful, partially successful, or completely failed.
 */
class ModifyGroupsImpl(
    private val executor: LdapExecutor,
    private val errors: LdapErrorMapper
) : ModifyGroupsUseCase {

    override suspend fun modifyGroups(
        userDn: String,
        addGroupDns: List<String>,
        removeGroupDns: List<String>
    ): Result<ModifyGroupsResult> {
        val changes = addGroupDns.map { it to ModificationType.ADD } +
            removeGroupDns.map { it to ModificationType.DELETE }
        val appliedDns = mutableListOf<String>()
        val failures = mutableListOf<Pair<String, AdError>>()

        for ((index, change) in changes.withIndex()) {
            val (groupDn, type) = change
            val error = modifyMember(groupDn, type, userDn)
            when {
                error == null -> appliedDns.add(groupDn)
                error.kind in CONNECTION_ERRORS -> {
                    // The server is gone: do not wait for a timeout on every remaining group.
                    changes.drop(index).mapTo(failures) { (dn, _) -> dn to error }
                    break
                }
                else -> failures.add(groupDn to error)
            }
        }
        return Result.success(ModifyGroupsResult(appliedDns, failures))
    }

    /** @return null on success */
    private suspend fun modifyMember(groupDn: String, type: ModificationType, userDn: String): AdError? =
        try {
            executor.execute { conn ->
                val result = conn.modify(ModifyRequest(groupDn, Modification(type, "member", userDn)))
                if (result.resultCode != ResultCode.SUCCESS) throw LDAPException(result)
            }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: LDAPException) {
            errors.map(e)
        } catch (e: AdError) {
            e
        } catch (e: Exception) {
            AdError(AdError.Kind.NETWORK, null, null, e.message)
        }

    private companion object {
        val CONNECTION_ERRORS = setOf(AdError.Kind.NETWORK, AdError.Kind.TIMEOUT, AdError.Kind.TLS)
    }
}
