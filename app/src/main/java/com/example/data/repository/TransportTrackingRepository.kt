package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.BusTrip
import com.example.data.model.LiveBusLocation
import com.example.data.model.SCHOOL_ID_MAIN
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.database.database
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.functions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class StartedTripResponse(
    val tripId: String,
    val schoolId: String,
    val busId: String,
    val routeId: String,
    val routeName: String,
    val status: String
)

data class DriverLocationIngestResponse(
    val accepted: Boolean,
    val promotedToLive: Boolean,
    val reason: String,
    val activeSource: String?,
    val failoverTriggered: Boolean
)

class TransportTrackingRepository(
    private val db: FirebaseFirestore,
    private val functions: FirebaseFunctions = Firebase.functions,
    private val rtdbProvider: () -> FirebaseDatabase? = {
        runCatching { Firebase.database }.getOrNull()
    }
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    suspend fun syncMyAccessClaims(): Result<Unit> {
        return try {
            functions.getHttpsCallable("syncMyAccessClaims").call().await()
            Firebase.auth.currentUser?.getIdToken(true)?.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("TransportRepo", "syncMyAccessClaims deferred: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun startBusTrip(busId: String, routeId: String): Result<StartedTripResponse> {
        return try {
            val payload = hashMapOf(
                "busId" to busId,
                "routeId" to routeId
            )
            val result = functions.getHttpsCallable("startBusTrip").call(payload).await()
            val map = result.getData() as? Map<*, *> ?: emptyMap<String, Any>()
            val tripId = map["tripId"]?.toString().orEmpty()
            require(tripId.isNotBlank()) { "Backend did not return a valid tripId." }
            Result.success(
                StartedTripResponse(
                    tripId = tripId,
                    schoolId = map["schoolId"]?.toString()?.ifBlank { SCHOOL_ID_MAIN } ?: SCHOOL_ID_MAIN,
                    busId = map["busId"]?.toString()?.ifBlank { busId } ?: busId,
                    routeId = map["routeId"]?.toString().orEmpty(),
                    routeName = map["routeName"]?.toString().orEmpty(),
                    status = map["status"]?.toString().orEmpty().ifBlank { "active" }
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun endBusTrip(tripId: String): Result<Unit> {
        return try {
            functions.getHttpsCallable("endBusTrip")
                .call(hashMapOf("tripId" to tripId))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun ingestDriverLocation(
        busId: String,
        tripId: String,
        latitude: Double,
        longitude: Double,
        speedMps: Float,
        bearingDeg: Float,
        accuracyMeters: Float,
        deviceTimestampMs: Long
    ): Result<DriverLocationIngestResponse> {
        return try {
            val payload = hashMapOf(
                "busId" to busId,
                "tripId" to tripId,
                "latitude" to latitude,
                "longitude" to longitude,
                "speed" to speedMps.toDouble(),
                "bearing" to bearingDeg.toDouble(),
                "accuracy" to accuracyMeters.toDouble(),
                "deviceTimestampMs" to deviceTimestampMs
            )
            val result = functions.getHttpsCallable("ingestDriverLocation").call(payload).await()
            val map = result.getData() as? Map<*, *> ?: emptyMap<String, Any>()
            Result.success(
                DriverLocationIngestResponse(
                    accepted = map["accepted"] as? Boolean ?: true,
                    promotedToLive = map["promotedToLive"] as? Boolean ?: false,
                    reason = map["reason"]?.toString().orEmpty(),
                    activeSource = map["activeSource"]?.toString(),
                    failoverTriggered = map["failoverTriggered"] as? Boolean ?: false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeDriverTrips(schoolId: String, driverUid: String): Flow<List<BusTrip>> {
        if (driverUid.isBlank()) return flowOf(emptyList())
        return db.collection("busTrips")
            .whereEqualTo("schoolId", schoolId)
            .whereEqualTo("driverUid", driverUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(BusTrip::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.startedAt?.seconds ?: 0L }
            }
            .catch { emit(emptyList()) }
    }

    fun observeBusTripState(busId: String): Flow<String> {
        if (busId.isBlank()) return flowOf("idle")
        return db.collection("buses").document(busId)
            .snapshots()
            .map { snap -> snap.getString("activeTripStatus") ?: "idle" }
            .catch { emit("idle") }
    }

    fun observeLiveBusLocation(schoolId: String, busId: String): Flow<LiveBusLocation?> {
        if (busId.isBlank()) return flowOf(null)
        val database = rtdbProvider() ?: return flowOf(null)
        return callbackFlow {
            val ref = database.getReference("schools/$schoolId/liveBuses/$busId")
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (!snapshot.exists()) {
                        trySend(null)
                        return
                    }
                    val lat = snapshot.child("latitude").getValue(Double::class.java)
                    val lng = snapshot.child("longitude").getValue(Double::class.java)
                    if (lat == null || lng == null) {
                        trySend(null)
                        return
                    }
                    val loc = LiveBusLocation(
                        latitude = lat,
                        longitude = lng,
                        speed = snapshot.child("speed").getValue(Double::class.java) ?: 0.0,
                        bearing = snapshot.child("bearing").getValue(Double::class.java) ?: 0.0,
                        accuracy = snapshot.child("accuracy").getValue(Double::class.java) ?: 0.0,
                        updatedAt = snapshot.child("updatedAt").getValue(Long::class.java) ?: 0L,
                        source = snapshot.child("source").getValue(String::class.java) ?: "driver_phone",
                        tripId = snapshot.child("tripId").getValue(String::class.java).orEmpty(),
                        tripStatus = snapshot.child("tripStatus").getValue(String::class.java) ?: "idle"
                    )
                    trySend(loc)
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w("TransportRepo", "RTDB liveBuses cancelled: ${error.message}")
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }
}
