package ru.kovalenko

import at.favre.lib.crypto.bcrypt.BCrypt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PasswordHasher {
    suspend fun hash(password: String): String =
        withContext(Dispatchers.Default) {
            BCrypt.withDefaults().hashToString(12, password.toCharArray())
        }

    suspend fun verify(
        password: String,
        hash: String,
    ): Boolean =
        withContext(Dispatchers.Default) {
            BCrypt.verifyer().verify(password.toCharArray(), hash).verified
        }
}
