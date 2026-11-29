package com.example.data.repository

import android.content.Context
import com.example.data.firebase.OperationType
import com.example.data.firebase.getFirebaseAuthOrNull
import com.example.data.firebase.getFirestoreOrNull
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.resolveOptionalStringResource
import com.example.data.model.ConnectedFriend
import com.example.data.model.FriendLink
import com.example.data.model.GroupInviteRecord
import com.example.data.model.GroupMessage
import com.example.data.model.GroupMessageType
import com.example.data.model.InviteCodeRecord
import com.example.data.model.LiveBeacon
import com.example.data.model.SquadGroup
import com.example.data.model.TripPlan
import com.example.data.model.TripStatus
import com.example.data.model.UserProfile
import com.example.data.service.LiveLocationWebSocketClient
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.net.URI
import java.util.Locale

class WaylineRepository(
    private val firestoreOrNull: FirebaseFirestore?,
    private val auth: FirebaseAuth? = getFirebaseAuthOrNull()
) {
    private val db: FirebaseFirestore
        get() = firestoreOrNull
            ?: throw IllegalStateException("Cloud sync is not configured in this APK build.")

    constructor(context: Context) : this(
        getFirestoreOrNull(
            context.applicationContext.resolveOptionalStringResource("firestore_database_id") ?: "(default)"
        ),
        getFirebaseAuthOrNull()
    )

    private fun requireUserId(): String {
        return auth?.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun generateCode(prefix: String, seed: String): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val hash = seed.fold(1125899906842597L) { acc, c -> acc * 31L + c.code }
        val chars = CharArray(6) { i ->
            val idx = (((hash ushr (i * 5)) xor (i * 17L)) and 0x7FFFFFFFL) % alphabet.length
            alphabet[idx.toInt()]
        }
        return "$prefix-${String(chars)}"
    }

    /**
     * Normalizes chunked/spaced user inputs like "WL-84K9-MX" or "grp way1 01"
     * into the canonical Firestore document ID format ("WL-84K9MX" / "GRP-WAY101").
     */
    private fun normalizeCode(rawCode: String, expectedPrefix: String): String {
        val stripped = rawCode.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "")
        return if (stripped.startsWith(expectedPrefix) && stripped.length > expectedPrefix.length) {
            "$expectedPrefix-${stripped.removePrefix(expectedPrefix)}"
        } else {
            rawCode.trim().uppercase(Locale.US)
        }
    }

    suspend fun ensureUserProfileAndBeacon(
        user: FirebaseUser,
        initialLat: Double,
        initialLng: Double,
        gpsActive: Boolean,
        internetActive: Boolean
    ): Result<UserProfile> {
        val uid = user.uid
        val userPath = "users/$uid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Signed-in user mismatch." }

            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (existing != null) {
                    ensureBeaconExists(uid, existing)
                    ensureInviteCodeExists(uid, existing.inviteCode, existing.displayName)
                    return Result.success(existing)
                }
            }

            val displayName = (user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "Quick Map Explorer").take(60)
            val code = generateCode("WL", uid)
            val photoUrl = sanitizeCloudPhotoUrl(user.photoUrl?.toString())

            val profilePayload = mapOf<String, Any?>(
                "userId" to uid,
                "displayName" to displayName,
                "inviteCode" to code,
                "photoUrl" to photoUrl,
                "latitude" to initialLat.coerceIn(-90.0, 90.0),
                "longitude" to initialLng.coerceIn(-180.0, 180.0),
                "accuracyMeters" to 20.0,
                "speedKmh" to 0.0,
                "heading" to 0.0,
                "gpsActive" to gpsActive,
                "internetActive" to internetActive,
                "aiEnhanced" to false,
                "shareLocationWithCircle" to true,
                "bleRelayEnabled" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            userRef.set(profilePayload).await()

            val invitePayload = mapOf(
                "ownerUid" to uid,
                "code" to code,
                "displayName" to displayName,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("invite_codes").document(code).set(invitePayload).await()

            val beaconPayload = mapOf<String, Any?>(
                "ownerUid" to uid,
                "displayName" to displayName,
                "inviteCode" to code,
                "photoUrl" to photoUrl,
                "latitude" to initialLat.coerceIn(-90.0, 90.0),
                "longitude" to initialLng.coerceIn(-180.0, 180.0),
                "accuracyMeters" to 20.0,
                "speedKmh" to 0.0,
                "heading" to 0.0,
                "gpsActive" to gpsActive,
                "internetActive" to internetActive,
                "aiEnhanced" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("beacons").document(uid).set(beaconPayload).await()

            val created = userRef.get().await().toObject(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: UserProfile(
                id = uid,
                userId = uid,
                displayName = displayName,
                inviteCode = code,
                photoUrl = photoUrl,
                latitude = initialLat,
                longitude = initialLng,
                gpsActive = gpsActive,
                internetActive = internetActive
            )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    private suspend fun ensureInviteCodeExists(uid: String, code: String, displayName: String) {
        val ref = db.collection("invite_codes").document(code)
        val snap = ref.get().await()
        if (!snap.exists()) {
            ref.set(
                mapOf(
                    "ownerUid" to uid,
                    "code" to code,
                    "displayName" to displayName.take(60),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private suspend fun ensureBeaconExists(uid: String, profile: UserProfile) {
        val ref = db.collection("beacons").document(uid)
        val snap = ref.get().await()
        if (!snap.exists()) {
            val payload = mapOf<String, Any?>(
                "ownerUid" to uid,
                "displayName" to profile.displayName.take(60),
                "inviteCode" to profile.inviteCode,
                "photoUrl" to profile.photoUrl,
                "latitude" to profile.latitude,
                "longitude" to profile.longitude,
                "accuracyMeters" to profile.accuracyMeters,
                "speedKmh" to profile.speedKmh,
                "heading" to profile.heading,
                "gpsActive" to profile.gpsActive,
                "internetActive" to profile.internetActive,
                "aiEnhanced" to profile.aiEnhanced,
                "cityLabel" to profile.cityLabel,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val firestore = firestoreOrNull ?: run {
            emit(null)
            return@flow
        }
        val path = "users/$userId"
        emitAll(
            firestore.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth?.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun updateLiveLocation(
        userId: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        speedKmh: Double,
        heading: Double,
        gpsActive: Boolean,
        internetActive: Boolean,
        aiEnhanced: Boolean,
        aiSummary: String? = null,
        cityLabel: String? = null
    ): Result<Unit> {
        val path = "beacons/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user beacon write." }

            val safeLat = latitude.coerceIn(-90.0, 90.0)
            val safeLng = longitude.coerceIn(-180.0, 180.0)
            val safeAcc = accuracyMeters.coerceIn(0.0, 100000.0)
            val safeSpeed = speedKmh.coerceIn(0.0, 1500.0)
            val safeHeading = ((heading % 360.0) + 360.0) % 360.0

            val userUpdates = mutableMapOf<String, Any>(
                "latitude" to safeLat,
                "longitude" to safeLng,
                "accuracyMeters" to safeAcc,
                "speedKmh" to safeSpeed,
                "heading" to safeHeading,
                "gpsActive" to gpsActive,
                "internetActive" to internetActive,
                "aiEnhanced" to aiEnhanced,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            aiSummary?.take(240)?.let { userUpdates["aiSummary"] = it }
            cityLabel?.take(80)?.let { userUpdates["cityLabel"] = it }

            val beaconUpdates = mutableMapOf<String, Any>(
                "latitude" to safeLat,
                "longitude" to safeLng,
                "accuracyMeters" to safeAcc,
                "speedKmh" to safeSpeed,
                "heading" to safeHeading,
                "gpsActive" to gpsActive,
                "internetActive" to internetActive,
                "aiEnhanced" to aiEnhanced,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            cityLabel?.take(80)?.let { beaconUpdates["cityLabel"] = it }
            aiSummary?.take(120)?.let { beaconUpdates["statusNote"] = it }

            val batch = db.batch()
            batch.update(db.collection("users").document(uid), userUpdates)
            batch.update(db.collection("beacons").document(uid), beaconUpdates)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDisplayName(
        userId: String,
        displayName: String,
        inviteCode: String? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user profile write." }
            val cleanName = displayName.trim().ifBlank { "Quick Map Explorer" }.take(60)
            val batch = db.batch()
            batch.update(
                db.collection("users").document(uid),
                mapOf("displayName" to cleanName, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("beacons").document(uid),
                mapOf("displayName" to cleanName, "updatedAt" to FieldValue.serverTimestamp())
            )
            if (!inviteCode.isNullOrBlank()) {
                val canonical = normalizeCode(inviteCode, "WL")
                batch.update(
                    db.collection("invite_codes").document(canonical),
                    mapOf("displayName" to cleanName)
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun sanitizeCloudPhotoUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.take(500)?.takeIf { it.isNotEmpty() } ?: return null
        if (Regex("^avatar:[a-z0-9_]{1,32}$").matches(trimmed)) return trimmed
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        return if (uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
            trimmed
        } else {
            null
        }
    }

    suspend fun updateProfilePhoto(userId: String, photoUrl: String?): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user photo write." }
            val safeUrl = sanitizeCloudPhotoUrl(photoUrl)
            val batch = db.batch()
            batch.update(
                db.collection("users").document(uid),
                mapOf("photoUrl" to safeUrl, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("beacons").document(uid),
                mapOf("photoUrl" to safeUrl, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWsRelayUrl(userId: String, wsUrl: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user settings write." }
            val trimmed = wsUrl.trim().take(250)
            require(trimmed.isEmpty() || LiveLocationWebSocketClient.isSafeRelayUrl(trimmed)) {
                "WebSocket relay must be a valid public wss:// URL."
            }
            db.collection("users").document(uid).update(
                mapOf(
                    "wsRelayUrl" to trimmed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePrivacyPreferences(
        userId: String,
        shareLocationWithCircle: Boolean? = null,
        bleRelayEnabled: Boolean? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user preference write." }
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            shareLocationWithCircle?.let { updates["shareLocationWithCircle"] = it }
            bleRelayEnabled?.let { updates["bleRelayEnabled"] = it }
            if (updates.size <= 1) return Result.success(Unit)
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Permanently deletes the signed-in user's cloud data across Firestore
     * (subcollections: friends, trips, devices; owned invite code; live beacon;
     * owned/joined circle membership; and root user profile) for Google Play Data Deletion compliance.
     */
    suspend fun deleteAllUserCloudData(
        userId: String,
        inviteCode: String?
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user cloud data deletion." }

            val userRef = db.collection("users").document(uid)

            // 1. Delete user-scoped subcollections safely
            listOf("friends", "trips", "devices").forEach { sub ->
                val docs = runCatching { userRef.collection(sub).get().await().documents }.getOrDefault(emptyList())
                docs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    runCatching { batch.commit().await() }
                }
            }

            // 2. Clean up owned groups or leave joined groups
            val memberGroups = runCatching {
                db.collection("groups").whereArrayContains("memberUids", uid).get().await().documents
            }.getOrDefault(emptyList())
            memberGroups.forEach { groupDoc ->
                val ownerId = groupDoc.getString("ownerId")
                val joinCode = groupDoc.getString("joinCode")
                if (ownerId == uid) {
                    if (!joinCode.isNullOrBlank()) {
                        runCatching { db.collection("group_invites").document(joinCode).delete().await() }
                    }
                    runCatching { groupDoc.reference.delete().await() }
                } else {
                    val currentMembers = (groupDoc.get("memberUids") as? List<*>)
                        ?.filterIsInstance<String>()
                        .orEmpty()
                    val remaining = currentMembers.filterNot { it == uid }
                    if (remaining.isNotEmpty() && remaining.size == currentMembers.size - 1) {
                        runCatching {
                            groupDoc.reference.update(
                                mapOf(
                                    "memberUids" to remaining,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                    }
                }
            }

            // 3. Delete invite code, live beacon, and root profile document
            if (!inviteCode.isNullOrBlank()) {
                val canonical = normalizeCode(inviteCode, "WL")
                runCatching { db.collection("invite_codes").document(canonical).delete().await() }
            }
            runCatching { db.collection("beacons").document(uid).delete().await() }
            runCatching { userRef.delete().await() }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun connectFriendByInviteCode(userId: String, rawCode: String): Result<FriendLink> {
        val cleanCode = normalizeCode(rawCode, "WL")
        val lookupPath = "invite_codes/$cleanCode"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user friend connect." }
            require(cleanCode.length in 6..16 && cleanCode.matches(Regex("^[A-Z0-9\\-]+$"))) {
                "Invite code format should look like WL-7K9P2M."
            }

            val codeSnap = db.collection("invite_codes").document(cleanCode).get().await()
            if (!codeSnap.exists()) {
                return Result.failure(IllegalArgumentException("No Quick Map account found for code $cleanCode."))
            }
            val invite = codeSnap.toObject(
                InviteCodeRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Unable to read invite code record."))

            if (invite.ownerUid == uid) {
                return Result.failure(IllegalArgumentException("That is your own Quick Map invite code. Share it with a friend!"))
            }

            val friendDocRef = db.collection("users").document(uid)
                .collection("friends").document(invite.ownerUid)

            val payload = mapOf(
                "friendUid" to invite.ownerUid,
                "displayName" to invite.displayName.take(60),
                "inviteCode" to cleanCode,
                "createdAt" to FieldValue.serverTimestamp()
            )
            friendDocRef.set(payload).await()

            Result.success(
                FriendLink(
                    id = invite.ownerUid,
                    friendUid = invite.ownerUid,
                    displayName = invite.displayName,
                    inviteCode = cleanCode
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, lookupPath)
            Result.failure(e)
        }
    }

    suspend fun removeFriend(userId: String, friendUid: String): Result<Unit> {
        val path = "users/$userId/friends/$friendUid"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user delete." }
            db.collection("users").document(uid).collection("friends").document(friendUid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeConnectedFriendsWithBeacons(userId: String): Flow<List<ConnectedFriend>> {
        val firestore = firestoreOrNull ?: return flowOf(emptyList())
        val friendsPath = "users/$userId/friends"
        return firestore.collection("users").document(userId).collection("friends")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FriendLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .flatMapLatest { links ->
                if (links.isEmpty()) {
                    flowOf(emptyList())
                } else {
                    val beaconFlows = links.map { link ->
                        firestore.collection("beacons").document(link.friendUid)
                            .snapshots()
                            .map { snap ->
                                val beacon = if (snap.exists()) {
                                    snap.toObject(LiveBeacon::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                } else null
                                ConnectedFriend(link = link, beacon = beacon)
                            }
                            .catch { err ->
                                val fsErr = generateSequence<Throwable>(err) { it.cause }
                                    .filterIsInstance<FirebaseFirestoreException>()
                                    .firstOrNull()
                                if (fsErr == null && err is CancellationException) {
                                    throw err
                                }
                                emit(ConnectedFriend(link = link, beacon = null))
                            }
                    }
                    combine(beaconFlows) { array -> array.toList() }
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth?.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, friendsPath)
                }
                throw error
            }
    }

    // --- SQUAD GROUPS & DISCORD-LIKE GROUP MESSAGING ---

    fun observeGroups(userId: String): Flow<List<SquadGroup>> = flow {
        val firestore = firestoreOrNull ?: run {
            emit(emptyList())
            return@flow
        }
        val path = "groups"
        emitAll(
            firestore.collection("groups")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SquadGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth?.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createSquadGroup(
        userId: String,
        name: String,
        description: String?,
        memberUids: List<String>
    ): Result<SquadGroup> {
        val path = "groups"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user group create." }
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Squad name cannot be empty." }

            val groupRef = db.collection("groups").document()
            val joinCode = generateCode("GRP", groupRef.id)
            val allMembers = (listOf(uid) + memberUids).distinct().take(50)

            val groupPayload = mapOf<String, Any?>(
                "ownerId" to uid,
                "name" to cleanName,
                "description" to description?.trim()?.takeIf { it.isNotBlank() }?.take(200),
                "joinCode" to joinCode,
                "memberUids" to allMembers,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            groupRef.set(groupPayload).await()

            db.collection("group_invites").document(joinCode).set(
                mapOf(
                    "groupId" to groupRef.id,
                    "ownerId" to uid,
                    "joinCode" to joinCode,
                    "groupName" to cleanName,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(
                SquadGroup(
                    id = groupRef.id,
                    ownerId = uid,
                    name = cleanName,
                    description = description?.trim()?.takeIf { it.isNotBlank() },
                    joinCode = joinCode,
                    memberUids = allMembers
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinSquadGroupByCode(userId: String, rawCode: String): Result<String> {
        val cleanCode = normalizeCode(rawCode, "GRP")
        val path = "group_invites/$cleanCode"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user group join." }
            require(cleanCode.length in 6..16 && cleanCode.matches(Regex("^[A-Z0-9\\-]+$"))) {
                "Squad code should look like GRP-4X8N2K."
            }

            val inviteSnap = db.collection("group_invites").document(cleanCode).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("No squad channel found for code $cleanCode."))
            }
            val invite = inviteSnap.toObject(
                GroupInviteRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Invalid squad invite data."))

            db.collection("groups").document(invite.groupId).update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(invite.groupId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupMeetup(
        groupId: String,
        meetupName: String,
        lat: Double,
        lng: Double,
        summary: String
    ): Result<Unit> {
        val path = "groups/$groupId"
        return try {
            requireUserId()
            db.collection("groups").document(groupId).update(
                mapOf(
                    "meetupName" to meetupName.take(100),
                    "meetupLat" to lat.coerceIn(-90.0, 90.0),
                    "meetupLng" to lng.coerceIn(-180.0, 180.0),
                    "meetupSummary" to summary.take(600),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun directMessageGroupId(uidA: String, uidB: String): String {
        val (first, second) = if (uidA <= uidB) uidA to uidB else uidB to uidA
        val safeFirst = first.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(56)
        val safeSecond = second.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(56)
        return "dm_${safeFirst}_${safeSecond}".take(128)
    }

    /**
     * Ensures a real cloud-synced 1-on-1 Direct Message room exists between two different signed-in
     * Quick Map profiles (`groups/dm_<uidA>_<uidB>`), passing zero-trust Firestore rules cleanly.
     */
    suspend fun ensureDirectMessageRoom(
        userId: String,
        friendUid: String,
        friendDisplayName: String,
        alreadyExistsLocally: Boolean
    ): Result<String> {
        val dmId = directMessageGroupId(userId, friendUid)
        if (alreadyExistsLocally) return Result.success(dmId)
        val path = "groups/$dmId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user DM creation." }
            val cleanName = friendDisplayName.trim().ifBlank { "Direct Chat" }.take(60)
            val joinCode = generateCode("DM", dmId)
            val members = listOf(uid, friendUid).distinct()
            val payload = mapOf(
                "ownerId" to uid,
                "name" to cleanName,
                "description" to "Direct chat",
                "joinCode" to joinCode,
                "memberUids" to members,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            // If the other user already created this DM room, set() raises PERMISSION_DENIED on update
            // which we treat as success because the shared DM room already exists for both members!
            try {
                db.collection("groups").document(dmId).set(payload).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    throw e
                }
            }
            Result.success(dmId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeGroupMessages(groupId: String, userId: String): Flow<List<GroupMessage>> = flow {
        val firestore = firestoreOrNull ?: run {
            emit(emptyList())
            return@flow
        }
        val path = "groups/$groupId/messages"
        emitAll(
            firestore.collection("groups").document(groupId).collection("messages")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(GroupMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth?.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun sendGroupMessage(
        groupId: String,
        userId: String,
        senderName: String,
        text: String,
        memberUids: List<String>,
        messageType: GroupMessageType = GroupMessageType.TEXT,
        pinLat: Double? = null,
        pinLng: Double? = null,
        pinLabel: String? = null
    ): Result<Unit> {
        val path = "groups/$groupId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user message send." }
            val cleanText = text.trim().take(1000)
            require(cleanText.isNotEmpty()) { "Message cannot be empty." }

            val safeMembers = (memberUids + uid).distinct().take(50)
            val msgRef = db.collection("groups").document(groupId).collection("messages").document()
            val payload = mapOf<String, Any?>(
                "groupId" to groupId,
                "senderId" to uid,
                "senderName" to senderName.take(60),
                "text" to cleanText,
                "messageType" to messageType.name,
                "pinLat" to pinLat?.coerceIn(-90.0, 90.0),
                "pinLng" to pinLng?.coerceIn(-180.0, 180.0),
                "pinLabel" to pinLabel?.take(100),
                "memberUids" to safeMembers,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            msgRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- SAVED MULTI-CITY MEETUP TRIPS ---

    fun observeTrips(userId: String): Flow<List<TripPlan>> = flow {
        val firestore = firestoreOrNull ?: run {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/trips"
        emitAll(
            firestore.collection("users").document(userId).collection("trips")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(TripPlan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth?.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveTripPlan(
        userId: String,
        title: String,
        originSummaries: List<String>,
        meetupPlaceName: String,
        meetupLat: Double,
        meetupLng: Double,
        avgDistanceKm: Double,
        aiRationale: String
    ): Result<Unit> {
        val path = "users/$userId/trips"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user trip save." }
            val ref = db.collection("users").document(uid).collection("trips").document()
            val payload = mapOf(
                "title" to title.trim().ifBlank { "Meetup at $meetupPlaceName" }.take(80),
                "originSummaries" to originSummaries.take(20).ifEmpty { listOf("Current Location") },
                "meetupPlaceName" to meetupPlaceName.take(100),
                "meetupLat" to meetupLat.coerceIn(-90.0, 90.0),
                "meetupLng" to meetupLng.coerceIn(-180.0, 180.0),
                "avgDistanceKm" to avgDistanceKm.coerceIn(0.0, 40000.0),
                "aiRationale" to aiRationale.take(1000).ifBlank { "Calculated optimal central meetup hub." },
                "status" to TripStatus.PLANNED.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun completeTripPlan(userId: String, tripId: String): Result<Unit> {
        val path = "users/$userId/trips/$tripId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user trip update." }
            db.collection("users").document(uid).collection("trips").document(tripId).update(
                mapOf(
                    "status" to TripStatus.COMPLETED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTripPlan(userId: String, tripId: String): Result<Unit> {
        val path = "users/$userId/trips/$tripId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user trip delete." }
            db.collection("users").document(uid).collection("trips").document(tripId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- CLOUD-SYNCED TRACKED DEVICES & REMOTE FIND ACTIONS ---

    fun observeTrackedDevices(userId: String): Flow<List<com.example.data.model.TrackedDevice>> = flow {
        val firestore = firestoreOrNull ?: run {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/devices"
        emitAll(
            firestore.collection("users").document(userId).collection("devices")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        com.example.data.model.TrackedDevice::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.lastSeenAt }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth?.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertTrackedDevice(
        userId: String,
        device: com.example.data.model.TrackedDevice
    ): Result<Unit> {
        val cleanId = device.deviceId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100).ifBlank { "device_primary" }
        val path = "users/$userId/devices/$cleanId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user device write." }
            val ref = db.collection("users").document(uid).collection("devices").document(cleanId)
            val snap = ref.get().await()

            val safeLat = device.latitude.coerceIn(-90.0, 90.0)
            val safeLng = device.longitude.coerceIn(-180.0, 180.0)
            val safeAcc = device.accuracyMeters.coerceIn(0.0, 100000.0)
            val safeBatt = device.batteryPercent.coerceIn(-1, 100)
            val safeToken = device.deviceToken.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
                .take(32)
                .padEnd(24, '0')
            val safeName = device.name.trim().ifBlank { "My Device" }.take(60)
            val safeMsg = device.lostModeMessage?.trim()?.take(240)?.takeIf { it.isNotEmpty() }
            val safeBle = device.bleAddress?.trim()?.take(32)?.takeIf { it.isNotEmpty() }

            if (!snap.exists()) {
                val createPayload = mutableMapOf<String, Any?>(
                    "ownerUid" to uid,
                    "deviceId" to cleanId,
                    "name" to safeName,
                    "category" to device.resolvedCategory().name,
                    "deviceToken" to safeToken,
                    "bleAddress" to safeBle,
                    "latitude" to safeLat,
                    "longitude" to safeLng,
                    "accuracyMeters" to safeAcc,
                    "batteryPercent" to safeBatt,
                    "locationSource" to device.resolvedSource().name,
                    "lostModeEnabled" to device.lostModeEnabled,
                    "lostModeMessage" to safeMsg,
                    "ringRequestedAt" to device.ringRequestedAt.coerceAtLeast(0L),
                    "lastDisconnectedAt" to device.lastDisconnectedAt.coerceAtLeast(0L),
                    "lastSeenAt" to device.lastSeenAt.coerceAtLeast(0L),
                    "isOfflineRelayed" to device.isOfflineRelayed,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(createPayload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any?>(
                    "name" to safeName,
                    "category" to device.resolvedCategory().name,
                    "deviceToken" to safeToken,
                    "bleAddress" to safeBle,
                    "latitude" to safeLat,
                    "longitude" to safeLng,
                    "accuracyMeters" to safeAcc,
                    "batteryPercent" to safeBatt,
                    "locationSource" to device.resolvedSource().name,
                    "lostModeEnabled" to device.lostModeEnabled,
                    "lostModeMessage" to safeMsg,
                    "lastDisconnectedAt" to device.lastDisconnectedAt.coerceAtLeast(0L),
                    "lastSeenAt" to device.lastSeenAt.coerceAtLeast(0L),
                    "isOfflineRelayed" to device.isOfflineRelayed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun requestRemoteRing(
        userId: String,
        deviceId: String,
        requestedAtMs: Long = System.currentTimeMillis()
    ): Result<Unit> {
        val path = "users/$userId/devices/$deviceId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user remote ring." }
            db.collection("users").document(uid).collection("devices").document(deviceId).update(
                mapOf(
                    "ringRequestedAt" to requestedAtMs.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDeviceLostMode(
        userId: String,
        deviceId: String,
        enabled: Boolean,
        message: String?
    ): Result<Unit> {
        val path = "users/$userId/devices/$deviceId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user lost mode update." }
            db.collection("users").document(uid).collection("devices").document(deviceId).update(
                mapOf(
                    "lostModeEnabled" to enabled,
                    "lostModeMessage" to message?.trim()?.take(240)?.takeIf { it.isNotEmpty() },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTrackedDevice(userId: String, deviceId: String): Result<Unit> {
        val path = "users/$userId/devices/$deviceId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user device delete." }
            db.collection("users").document(uid).collection("devices").document(deviceId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- ANONYMOUS OFFLINE BLE CROWD-RELAY SIGHTINGS ---

    suspend fun uploadBleSighting(
        deviceToken: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        rssiDbm: Int
    ): Result<Unit> {
        val cleanToken = deviceToken.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }.lowercase(Locale.US)
        if (cleanToken.length !in 16..32) {
            return Result.failure(IllegalArgumentException("Invalid BLE device token format."))
        }
        val path = "ble_sightings/$cleanToken/reports"
        return try {
            val uid = requireUserId()
            val reportRef = db.collection("ble_sightings").document(cleanToken).collection("reports").document()
            val payload = mapOf(
                "reporterUid" to uid,
                "deviceToken" to cleanToken,
                "latitude" to latitude.coerceIn(-90.0, 90.0),
                "longitude" to longitude.coerceIn(-180.0, 180.0),
                "accuracyMeters" to accuracyMeters.coerceIn(0.0, 100000.0),
                "rssiDbm" to rssiDbm.coerceIn(-120, 0),
                "reportedAt" to FieldValue.serverTimestamp()
            )
            reportRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchAndConsumeBleSightings(
        deviceToken: String
    ): Result<List<com.example.data.model.BleSightingReport>> {
        val cleanToken = deviceToken.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }.lowercase(Locale.US)
        if (cleanToken.length !in 16..32) return Result.success(emptyList())
        val path = "ble_sightings/$cleanToken/reports"
        return try {
            requireUserId()
            val snap = db.collection("ble_sightings").document(cleanToken)
                .collection("reports")
                .limit(10)
                .get()
                .await()
            val reports = snap.toObjects(
                com.example.data.model.BleSightingReport::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedByDescending { it.reportedAt?.toDate()?.time ?: 0L }

            // Clean up consumed sightings so stale reports do not accumulate
            snap.documents.forEach { doc ->
                runCatching { doc.reference.delete().await() }
            }
            Result.success(reports)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }
}

