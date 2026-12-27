// Recordings Google Play downloads by itself right after the install. Filled by tools/voice/split.py for store builds.
plugins { id("com.android.asset-pack") }

assetPack {
    packName.set("voices")
    dynamicDelivery { deliveryType.set("fast-follow") }
}
