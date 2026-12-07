export type GpsSource = "driver_phone" | "hardware_tracker";

export type GpsSourceMode = "DRIVER_ONLY" | "HARDWARE_ONLY" | "BOTH";

export type TripStatus = "idle" | "active" | "ended" | "force_ended";

export interface CanonicalLocation {
  latitude: number;
  longitude: number;
  speed: number;
  bearing: number;
  accuracy: number;
  updatedAt: number;
  source: GpsSource;
  tripId: string;
  tripStatus: TripStatus;
}

export interface RawGpsInput {
  schoolId: string;
  busId: string;
  tripId: string;
  tripStatus: TripStatus;
  latitude: number;
  longitude: number;
  speed?: number;
  bearing?: number;
  accuracy: number;
  deviceTimestampMs: number;
  source: GpsSource;
}

export interface SourceCandidateState {
  latitude: number;
  longitude: number;
  speed: number;
  bearing: number;
  accuracy: number;
  deviceTimestampMs: number;
  updatedAt: number;
  healthy: boolean;
  tripId: string;
  lastError?: string;
}

export interface BusSourceDiagnostics {
  driver_phone?: SourceCandidateState;
  hardware_tracker?: SourceCandidateState;
  failoverActive?: boolean;
  activeSource?: GpsSource;
  lastFailoverReason?: string;
  lastFailoverAt?: number;
}

export interface BusGpsPolicy {
  mode: GpsSourceMode;
  primarySource: GpsSource;
  freshnessThresholdSec: number;
  maxAccuracyMeters: number;
}

export const DEFAULT_BUS_GPS_POLICY: BusGpsPolicy = {
  mode: "BOTH",
  primarySource: "driver_phone",
  freshnessThresholdSec: 45,
  maxAccuracyMeters: 150,
};

export interface FailoverEventPayload {
  schoolId: string;
  busId: string;
  tripId: string;
  fromSource: string;
  toSource: string;
  reason: string;
}
