package com.yoki.zarqaproduction.data.repository


import com.yoki.zarqaproduction.data.LiveCache
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.UserProfile
import com.yoki.zarqaproduction.data.model.alasanAksesDitolak
import com.yoki.zarqaproduction.data.model.normalizeUserRole
import kotlinx.coroutines.tasks.await
import timber.log.Timber

/** Penolakan dari aturan akun; pesannya ditampilkan apa adanya. */
class AksesDitolakException(message: String) : Exception(message)

class AuthRepository {

    private val auth = Firebase.auth
    private val firestore = Firebase.firestore

    val currentUser get() = auth.currentUser

    suspend fun login(email: String, password: String): Result<UserProfile> {
        return try {
            val result = auth.signInWithEmailAndPassword(email, password).await()
            val uid = result.user?.uid ?: return Result.failure(Exception("UID tidak ditemukan"))
            val profile = getUserProfile(uid)
            profile.alasanAksesDitolak()?.let {
                auth.signOut()
                return Result.failure(AksesDitolakException(it))
            }
            Result.success(profile)
        } catch (e: Exception) {
            Timber.e(e, "Login gagal")
            Result.failure(e)
        }
    }

    suspend fun getUserProfile(uid: String): UserProfile {
        return try {
            val doc = LiveCache.get(firestore.collection("users").document(uid))
            doc.toObject(UserProfile::class.java)
                ?.copy(uid = uid, role = normalizeUserRole(doc.getString("role") ?: ""))
                ?: UserProfile(uid = uid)
        } catch (e: Exception) {
            Timber.e(e, "Gagal ambil profil user")
            UserProfile(uid = uid)
        }
    }

    fun logout() {
        auth.signOut()
    }

    suspend fun saveFcmToken(uid: String, token: String) {
        try {
            firestore.collection("users").document(uid)
                .update("fcm_token", token)
                .await()
            Timber.d("FCM token disimpan untuk uid=$uid")
        } catch (e: Exception) {
            Timber.e(e, "Gagal simpan FCM token")
        }
    }
}
