package dev.blagogram

internal data class StandardGift(val key: String, val title: String, val cost: Int,
    val original: String, val bytes: Int, val sha: String)

internal val regularGifts = listOf(
    StandardGift("RegularHeart", "Сердце", 15, "5170145012310081615", 278157, "befb04c978694d57f95c8271686d6d49cd4e3663df838d4992eeed3e57535a13"),
    StandardGift("RegularBear", "Мишка", 15, "5170233102089322756", 241166, "03a0006b695242f40f3df425de4ed11b2ad2f06a5046b88381288dc9fd65a7a2"),
    StandardGift("RegularBox", "Подарок", 25, "5170250947678437525", 108576, "c867328d02aaeba04a3902e6b64862c8cffb494f166c770c6486c6f692ebc040"),
    StandardGift("RegularRose", "Роза", 25, "5168103777563050263", 137768, "e06bd9ac6659f0cdb65b443ec72c317555de165ac292d271991ce0b8f991a65f"),
    StandardGift("RegularCake", "Торт", 50, "5170144170496491616", 184839, "e51356fc476579b2d173e8d76228339fd1070a5338733f9b0b6a95a0d3fc1c65"),
    StandardGift("RegularFlowers", "Букет", 50, "5170314324215857265", 300864, "0b732ec9d000c43bda26caf15f5173407063305eae67853d343cec39c5b8064e"),
    StandardGift("RegularRocket", "Ракета", 50, "5170564780938756245", 196393, "4c1a23c4b17a603d24e0ed56a9525d097022961545348f5a7ed97b22927f41d6"),
    StandardGift("RegularCup", "Кубок", 100, "5168043875654172773", 209747, "7e890ee03f3852e4c4c9a9f262d17311b499a12d0bc161378d8834bd17e67a11"),
    StandardGift("RegularRing", "Кольцо", 100, "5170690322832818290", 242362, "5bd54df4f259b67af907854090fbbe2c91e448a74062bd595c779429284d5777"),
    StandardGift("RegularGem", "Бриллиант", 100, "5170521118301225164", 72957, "e6dda3dbbfb7797b6b48093d61f826145f8d396401f0d89abdf772541e106812"),
    StandardGift("RegularBottle", "Шампанское", 50, "6028601630662853006", 136290, "ff16394acc1ead69856653290733f00b2f18c4e10035ad6a444e44bbba057b41"),
    StandardGift("RegularCoconut", "Кокос", 100, "5832371318007268701", 74630, "ff6db49183e1c4beb5e5ba76e36614fc8cb786e8458de1ac12c1a7ca4e682b9f"),
    StandardGift("RegularFigurine", "Статуэтка Дурова", 500, "6003477390536213997", 57186, "e25f389449d104844647842a2eecf36d023634dea9ad8a9fd99bbdd6906622fb"),
    StandardGift("RegularCastle", "Песочный замок", 150, "5834918435477259676", 50050, "8a15c3eabb59e0244e88c2c4f4b1296aa7b3619c35c8851fb3e5467de165299d"),
    StandardGift("RegularBird", "Редкая птица", 250, "5832325860073407546", 6824, "ef67a5f11460a92127c0ff94c4e61231bf6d11405326356eca5adb727da5002c"),
    StandardGift("RegularPin", "Значок Telegram", 200, "5818708013426410448", 4068, "8e909b4994da877d94a00788ffc5e5fed21a0f25c44be499225ed294b919a746"),
    StandardGift("RegularRoses", "Восемь роз", 100, "5933770397739647689", 36538, "1439e0fcb001ecaaeb8ade9e79b3418dff961525d7c62ab09b873f7f70ca129d"),
).associateBy { it.key }

internal val specialKeys = setOf("RegularCoconut","RegularFigurine","RegularCastle","RegularBird","RegularPin","RegularRoses")
internal fun upgradeFlag(key:String) = if(key in specialKeys) "special_upgrade" else "regular_upgrade"
