package com.ott.tv.data.api

/**
 * Points at the live revera.ihub.live deployment rather than a local dev server, so
 * the app always sees real, complete catalog data and isn't tied to this machine's
 * LAN IP or a locally-running API/DB — no more re-editing this every time DHCP
 * reassigns an address, and no more local-only data (e.g. subtitle rows minted with
 * a dev-machine-only base URL) breaking playback on a real device. This needs to
 * become a real, build-variant-driven URL (a release buildConfigField, mirroring
 * how apps/web reads NEXT_PUBLIC_API_URL) before this app ships for real, so a
 * debug build can still point at a local backend when that's actually wanted.
 */
object NetworkConfig {
    const val BASE_URL = "http://revera.ihub.live/api/"
}
