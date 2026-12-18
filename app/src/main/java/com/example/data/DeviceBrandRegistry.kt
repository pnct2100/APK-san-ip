package com.example.data

enum class DeviceBrandKey(
    val displayName: String,
    val badgeText: String
) {
    HIKVISION("Hikvision / HiLook", "HIK"),
    DAHUA("Dahua", "DH"),
    KBVISION("KBVision", "KB"),
    IMOU("Imou", "IMOU"),
    EZVIZ("Ezviz", "EZ"),
    UNIVIEW("Uniview (UNV)", "UNV"),
    XMEYE("XMeye / NetSurveillance", "XM"),
    YOOSEE("Yoosee", "YS"),
    TPLINK("TP-Link", "TP"),
    RUIJIE("Ruijie / Reyee", "RJ"),
    MIKROTIK("MikroTik", "MT"),
    TENDA("Tenda", "TD"),
    TOTOLINK("TOTOLINK", "TT"),
    DRAYTEK("DrayTek", "DT"),
    UBIQUITI("Ubiquiti UniFi", "UF"),
    MERCUSYS("Mercusys", "MC"),
    VIETTEL("Viettel", "VT"),
    VNPT("VNPT", "VNPT"),
    FPT("FPT", "FPT"),
    ASUS("ASUS", "ASUS"),
    HUAWEI("Huawei", "HW"),
    ZTE("ZTE", "ZTE"),
    XIAOMI("Xiaomi", "MI"),
    SYNOLOGY("Synology NAS", "SYN"),
    APPLE("Apple", "iOS"),
    ESPRESSIF("Thiết bị IoT", "IoT")
}

object DeviceBrandRegistry {

    private val ouiMap: Map<String, DeviceBrandKey> = mapOf(
        // Hikvision / HiLook
        "44:19:B6" to DeviceBrandKey.HIKVISION,
        "BC:AD:28" to DeviceBrandKey.HIKVISION,
        "C0:56:E3" to DeviceBrandKey.HIKVISION,
        "54:C4:15" to DeviceBrandKey.HIKVISION,
        "18:68:CB" to DeviceBrandKey.HIKVISION,
        "A4:14:37" to DeviceBrandKey.HIKVISION,
        "28:57:BE" to DeviceBrandKey.HIKVISION,
        "4C:BD:8F" to DeviceBrandKey.HIKVISION,
        "64:DB:8B" to DeviceBrandKey.HIKVISION,
        "8C:E7:48" to DeviceBrandKey.HIKVISION,
        "94:E1:AC" to DeviceBrandKey.HIKVISION,
        "B4:A3:82" to DeviceBrandKey.HIKVISION,
        "C4:2F:90" to DeviceBrandKey.HIKVISION,
        "E0:CA:3C" to DeviceBrandKey.HIKVISION,

        // Ezviz
        "DC:FE:18" to DeviceBrandKey.EZVIZ,
        "AC:B5:7D" to DeviceBrandKey.EZVIZ,

        // Dahua / KBVision / Imou
        "3C:EF:8C" to DeviceBrandKey.DAHUA,
        "4C:11:BF" to DeviceBrandKey.DAHUA,
        "90:02:A9" to DeviceBrandKey.DAHUA,
        "A0:BD:1D" to DeviceBrandKey.DAHUA,
        "B4:4C:3B" to DeviceBrandKey.DAHUA,
        "BC:32:5F" to DeviceBrandKey.DAHUA,
        "E0:50:8B" to DeviceBrandKey.DAHUA,
        "F8:CE:07" to DeviceBrandKey.DAHUA,
        "FC:5F:49" to DeviceBrandKey.DAHUA,
        "9C:14:63" to DeviceBrandKey.DAHUA,
        "14:A7:8B" to DeviceBrandKey.DAHUA,
        "24:52:6A" to DeviceBrandKey.DAHUA,
        "38:AF:29" to DeviceBrandKey.DAHUA,
        "40:F4:13" to DeviceBrandKey.DAHUA,
        "6C:1C:71" to DeviceBrandKey.DAHUA,
        "74:C9:29" to DeviceBrandKey.DAHUA,
        "D4:43:0E" to DeviceBrandKey.DAHUA,

        // Uniview
        "48:EA:63" to DeviceBrandKey.UNIVIEW,
        "6C:5A:B0" to DeviceBrandKey.UNIVIEW,
        "E4:3E:C6" to DeviceBrandKey.UNIVIEW,

        // XMeye
        "00:12:16" to DeviceBrandKey.XMEYE,
        "00:12:17" to DeviceBrandKey.XMEYE,

        // TP-Link
        "50:C7:BF" to DeviceBrandKey.TPLINK,
        "E4:24:6C" to DeviceBrandKey.TPLINK,
        "98:DA:C4" to DeviceBrandKey.TPLINK,
        "14:75:90" to DeviceBrandKey.TPLINK,
        "30:B4:9E" to DeviceBrandKey.TPLINK,
        "24:4C:E3" to DeviceBrandKey.TPLINK,
        "7C:8B:CA" to DeviceBrandKey.TPLINK,
        "B0:BE:76" to DeviceBrandKey.TPLINK,
        "90:9A:4A" to DeviceBrandKey.TPLINK,
        "60:E3:27" to DeviceBrandKey.TPLINK,
        "F4:EC:38" to DeviceBrandKey.TPLINK,
        "D8:0D:17" to DeviceBrandKey.TPLINK,
        "A8:42:A1" to DeviceBrandKey.TPLINK,
        "1C:3B:F3" to DeviceBrandKey.TPLINK,
        "3C:52:A1" to DeviceBrandKey.TPLINK,
        "54:AF:97" to DeviceBrandKey.TPLINK,
        "AC:84:C6" to DeviceBrandKey.TPLINK,
        "C0:25:E9" to DeviceBrandKey.TPLINK,
        "E8:DE:27" to DeviceBrandKey.TPLINK,

        // Ruijie / Reyee
        "58:69:6C" to DeviceBrandKey.RUIJIE,
        "00:D0:F8" to DeviceBrandKey.RUIJIE,
        "30:0D:9E" to DeviceBrandKey.RUIJIE,
        "80:05:88" to DeviceBrandKey.RUIJIE,
        "B4:1C:30" to DeviceBrandKey.RUIJIE,
        "EC:B9:70" to DeviceBrandKey.RUIJIE,

        // MikroTik
        "CC:2D:E0" to DeviceBrandKey.MIKROTIK,
        "4C:5E:0C" to DeviceBrandKey.MIKROTIK,
        "C4:AD:34" to DeviceBrandKey.MIKROTIK,
        "DC:2C:6E" to DeviceBrandKey.MIKROTIK,
        "18:FD:74" to DeviceBrandKey.MIKROTIK,
        "08:55:31" to DeviceBrandKey.MIKROTIK,
        "74:4D:28" to DeviceBrandKey.MIKROTIK,
        "B8:69:F4" to DeviceBrandKey.MIKROTIK,

        // Tenda
        "C8:3A:35" to DeviceBrandKey.TENDA,
        "04:95:E6" to DeviceBrandKey.TENDA,
        "50:2B:73" to DeviceBrandKey.TENDA,
        "CC:2D:21" to DeviceBrandKey.TENDA,
        "D8:32:14" to DeviceBrandKey.TENDA,

        // TOTOLINK
        "78:44:76" to DeviceBrandKey.TOTOLINK,
        "E4:BE:ED" to DeviceBrandKey.TOTOLINK,
        "F4:28:53" to DeviceBrandKey.TOTOLINK,

        // DrayTek
        "00:1D:AA" to DeviceBrandKey.DRAYTEK,
        "14:49:BC" to DeviceBrandKey.DRAYTEK,
        "D4:9E:05" to DeviceBrandKey.DRAYTEK,

        // Ubiquiti UniFi
        "04:18:D6" to DeviceBrandKey.UBIQUITI,
        "24:A4:3C" to DeviceBrandKey.UBIQUITI,
        "74:83:C2" to DeviceBrandKey.UBIQUITI,
        "78:8A:20" to DeviceBrandKey.UBIQUITI,
        "80:2A:A8" to DeviceBrandKey.UBIQUITI,
        "B4:FB:E4" to DeviceBrandKey.UBIQUITI,
        "FC:EC:DA" to DeviceBrandKey.UBIQUITI,
        "E0:63:DA" to DeviceBrandKey.UBIQUITI,
        "68:D7:9A" to DeviceBrandKey.UBIQUITI,
        "F0:9F:C2" to DeviceBrandKey.UBIQUITI,

        // Mercusys
        "C0:06:C3" to DeviceBrandKey.MERCUSYS,
        "EC:41:18" to DeviceBrandKey.MERCUSYS,

        // ASUS
        "04:D9:F5" to DeviceBrandKey.ASUS,
        "1C:87:2C" to DeviceBrandKey.ASUS,
        "2C:56:DC" to DeviceBrandKey.ASUS,
        "38:D5:47" to DeviceBrandKey.ASUS,
        "4C:ED:FB" to DeviceBrandKey.ASUS,
        "70:8B:CD" to DeviceBrandKey.ASUS,
        "AC:9E:17" to DeviceBrandKey.ASUS,
        "B0:6E:BF" to DeviceBrandKey.ASUS,

        // Huawei
        "00:E0:FC" to DeviceBrandKey.HUAWEI,
        "24:09:95" to DeviceBrandKey.HUAWEI,
        "48:46:FB" to DeviceBrandKey.HUAWEI,
        "70:72:3C" to DeviceBrandKey.HUAWEI,
        "88:CE:FA" to DeviceBrandKey.HUAWEI,
        "CC:A2:23" to DeviceBrandKey.HUAWEI,
        "E0:24:7F" to DeviceBrandKey.HUAWEI,

        // ZTE
        "14:3E:BF" to DeviceBrandKey.ZTE,
        "28:93:FE" to DeviceBrandKey.ZTE,
        "54:22:F8" to DeviceBrandKey.ZTE,
        "78:96:82" to DeviceBrandKey.ZTE,
        "B4:B3:62" to DeviceBrandKey.ZTE,
        "CC:7B:35" to DeviceBrandKey.ZTE,
        "DC:02:8E" to DeviceBrandKey.ZTE,

        // Xiaomi
        "28:6C:07" to DeviceBrandKey.XIAOMI,
        "64:09:80" to DeviceBrandKey.XIAOMI,
        "78:11:DC" to DeviceBrandKey.XIAOMI,
        "34:CE:00" to DeviceBrandKey.XIAOMI,
        "50:64:2B" to DeviceBrandKey.XIAOMI,
        "8C:BE:BE" to DeviceBrandKey.XIAOMI,

        // Apple
        "28:CF:E9" to DeviceBrandKey.APPLE,
        "3C:22:FB" to DeviceBrandKey.APPLE,
        "A4:83:E7" to DeviceBrandKey.APPLE,
        "F0:18:98" to DeviceBrandKey.APPLE,

        // Espressif Smart/IoT
        "18:FE:34" to DeviceBrandKey.ESPRESSIF,
        "3C:71:BF" to DeviceBrandKey.ESPRESSIF,
        "80:7D:3A" to DeviceBrandKey.ESPRESSIF,
        "24:6F:28" to DeviceBrandKey.ESPRESSIF,
        "A4:CF:12" to DeviceBrandKey.ESPRESSIF,
        "EC:FA:BC" to DeviceBrandKey.ESPRESSIF
    )

    fun lookupBrandByMac(mac: String?): DeviceBrandKey? {
        if (mac.isNullOrBlank() || mac == "--") return null
        val normalized = mac.trim().uppercase().replace('-', ':')
        val parts = normalized.split(':')
        if (parts.size < 3) return null
        val oui = "${parts[0].padStart(2, '0')}:${parts[1].padStart(2, '0')}:${parts[2].padStart(2, '0')}"
        return ouiMap[oui]
    }

    fun resolveBrand(
        textHint: String? = null,
        macAddress: String? = null,
        ssid: String? = null
    ): DeviceBrandKey? {
        val lower = listOfNotNull(textHint, ssid).joinToString(" ").lowercase()
        val textMatch = when {
            "hikvision" in lower || "hilook" in lower || "app-webs" in lower || "dnvrs" in lower || "doc/page/login" in lower -> DeviceBrandKey.HIKVISION
            "kbvision" in lower -> DeviceBrandKey.KBVISION
            "imou" in lower -> DeviceBrandKey.IMOU
            "ezviz" in lower -> DeviceBrandKey.EZVIZ
            "dahua" in lower || "dh-" in lower || "web service" in lower || "lechange" in lower -> DeviceBrandKey.DAHUA
            "uniview" in lower || "unv" in lower -> DeviceBrandKey.UNIVIEW
            "netsurveillance" in lower || "xmeye" in lower -> DeviceBrandKey.XMEYE
            "yoosee" in lower -> DeviceBrandKey.YOOSEE
            "tp-link" in lower || "tplink" in lower -> DeviceBrandKey.TPLINK
            "ruijie" in lower || "reyee" in lower -> DeviceBrandKey.RUIJIE
            "mikrotik" in lower -> DeviceBrandKey.MIKROTIK
            "tenda" in lower -> DeviceBrandKey.TENDA
            "totolink" in lower -> DeviceBrandKey.TOTOLINK
            "draytek" in lower -> DeviceBrandKey.DRAYTEK
            "unifi" in lower || "ubiquiti" in lower || "ubnt" in lower -> DeviceBrandKey.UBIQUITI
            "mercusys" in lower -> DeviceBrandKey.MERCUSYS
            "viettel" in lower -> DeviceBrandKey.VIETTEL
            "vnpt" in lower -> DeviceBrandKey.VNPT
            "fpt" in lower -> DeviceBrandKey.FPT
            "asus" in lower -> DeviceBrandKey.ASUS
            "huawei" in lower -> DeviceBrandKey.HUAWEI
            "zte" in lower -> DeviceBrandKey.ZTE
            "xiaomi" in lower || "redmi" in lower || "mi_" in lower -> DeviceBrandKey.XIAOMI
            "synology" in lower -> DeviceBrandKey.SYNOLOGY
            "iphone" in lower || "ipad" in lower || "macbook" in lower || "apple" in lower -> DeviceBrandKey.APPLE
            else -> null
        }
        return textMatch ?: lookupBrandByMac(macAddress)
    }
}
