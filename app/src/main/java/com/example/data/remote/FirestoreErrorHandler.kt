package com.example.data.remote

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val wireValue: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

private const val TAG = "FirestoreError"

/**
 * Structured error logger matching the project's Firestore error-handling standard.
 * Never logs PII values from dream text or raw tokens.
 */
fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String,
) {
    val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
    val providerList = JSONArray()
    user?.providerData?.forEach { info ->
        providerList.put(
            JSONObject()
                .put("providerId", info.providerId)
                .put("hasEmail", !info.email.isNullOrBlank())
        )
    }

    val payload = JSONObject()
        .put("error", exception.message ?: exception.javaClass.simpleName)
        .put("operationType", operationType.wireValue)
        .put("path", path)
        .put(
            "authInfo",
            JSONObject()
                .put("userId", user?.uid ?: "")
                .put("hasUser", user != null)
                .put("emailVerified", user?.isEmailVerified ?: false)
                .put("providerCount", user?.providerData?.size ?: 0)
                .put("providers", providerList)
        )

    Log.e(TAG, payload.toString(), exception)
}
