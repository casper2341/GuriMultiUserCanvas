package com.guri.core.network.service.impl

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration
import com.guri.core.common.AppConstants
import com.google.firebase.firestore.FirebaseFirestore
import com.guri.core.model.Result
import com.guri.core.model.User
import com.guri.core.network.service.UserNetworkService
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserNetworkServiceImpl @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : UserNetworkService {
    
    private val usersCollection = firestore.collection(AppConstants.FIREBASE_USERS_PATH)
    
    override suspend fun getCurrentUser(): Result<User> {
        return try {
            val firebaseUser = firebaseAuth.currentUser
            if (firebaseUser != null) {
                val userDoc = usersCollection.document(firebaseUser.uid).get().await()
                if (userDoc.exists()) {
                    Result.success(userDoc.toObject(User::class.java) ?: createUserFromFirebaseUser(firebaseUser))
                } else {
                    val newUser = createUserFromFirebaseUser(firebaseUser)
                    usersCollection.document(newUser.id).set(newUser).await()
                    Result.success(newUser)
                }
            } else {
                Result.error(Exception("No user is signed in"))
            }
        } catch (e: Exception) {
            Result.error(e)
        }
    }
    
    override suspend fun signInAnonymously(): Result<User> {
        return try {
            val authResult = firebaseAuth.signInAnonymously().await()
            val firebaseUser = authResult.user
            if (firebaseUser != null) {
                val newUser = createUserFromFirebaseUser(firebaseUser)
                // A transaction, not a plain set(): Firestore hears about the new user a moment after
                // the sign-in returns, and a set() sent before that is queued for the previous user
                // (nobody), so it is never sent and the sign-in never finishes. A transaction takes
                // the token that is current when it commits.
                val ref = usersCollection.document(newUser.id)
                firestore.runTransaction { it.set(ref, newUser); null }.await()
                Result.success(newUser)
            } else {
                Result.error(Exception("Failed to sign in anonymously"))
            }
        } catch (e: Exception) {
            Result.error(e)
        }
    }
    
    override suspend fun signOut(): Result<Unit> {
        return try {
            firebaseAuth.signOut()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.error(e)
        }
    }
    
    override suspend fun updateUserProfile(user: User): Result<Unit> {
        return try {
            usersCollection.document(user.id).set(user).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.error(e)
        }
    }
    
    override suspend fun getUserById(userId: String): Result<User> {
        return try {
            val userDoc = usersCollection.document(userId).get().await()
            if (userDoc.exists()) {
                Result.success(userDoc.toObject(User::class.java) ?: 
                    User(id = userId, name = "Unknown User"))
            } else {
                Result.error(Exception("User not found"))
            }
        } catch (e: Exception) {
            Result.error(e)
        }
    }
    
    override fun observeCurrentUser(): Flow<Result<User>> = callbackFlow {
        // The profile listener of whoever is signed in now: replaced when that changes, and removed
        // with the flow (it used to be left running, still reading, after every sign-in change).
        var profileListener: ListenerRegistration? = null
        val authStateListener = FirebaseAuth.AuthStateListener { auth ->
            profileListener?.remove()
            profileListener = null
            val firebaseUser = auth.currentUser
            if (firebaseUser != null) {
                profileListener = usersCollection.document(firebaseUser.uid)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            trySend(Result.error(error))
                            return@addSnapshotListener
                        }
                        
                        if (snapshot != null && snapshot.exists()) {
                            val user = snapshot.toObject(User::class.java)
                            if (user != null) {
                                trySend(Result.success(user))
                            } else {
                                val newUser = createUserFromFirebaseUser(firebaseUser)
                                trySend(Result.success(newUser))
                            }
                        } else {
                            val newUser = createUserFromFirebaseUser(firebaseUser)
                            trySend(Result.success(newUser))
                        }
                    }
            } else {
                trySend(Result.error(Exception("No user is signed in")))
            }
        }
        
        firebaseAuth.addAuthStateListener(authStateListener)
        
        awaitClose {
            firebaseAuth.removeAuthStateListener(authStateListener)
            profileListener?.remove()
        }
    }
    
    private fun createUserFromFirebaseUser(firebaseUser: com.google.firebase.auth.FirebaseUser): User {
        return User(
            id = firebaseUser.uid,
            name = firebaseUser.displayName ?: "User-${firebaseUser.uid.take(5)}",
            email = firebaseUser.email ?: "",
            photoUrl = firebaseUser.photoUrl?.toString(),
            isAnonymous = firebaseUser.isAnonymous
        )
    }
}
