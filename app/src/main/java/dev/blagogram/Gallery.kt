package dev.blagogram

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.*

val designs =
    linkedMapOf(
        "EmeraldPlush" to "Plush Pepe · Emerald Plush",
        "Pumpkin" to "Plush Pepe · Pumpkin",
        "AquaPlush" to "Plush Pepe · Aqua Plush",
        "MidasPepe" to "Plush Pepe · Midas Pepe",
        "RktAlienPizza" to "Stellar Rocket · Alien Pizza",
        "RktAstroPeach" to "Stellar Rocket · Astro Peach",
        "RktBabyCarrot" to "Stellar Rocket · Baby Carrot",
        "RktBanana" to "Stellar Rocket · Banana",
        "RktBitcoin" to "Stellar Rocket · Bitcoin",
        "RktBlackWing" to "Stellar Rocket · Black Wing",
        "RktCardboard" to "Stellar Rocket · Cardboard",
        "RktCheckered" to "Stellar Rocket · Checkered",
        "RktChrome" to "Stellar Rocket · Chrome",
        "RktCleverBird" to "Stellar Rocket · Clever Bird",
        "RktDoomsday" to "Stellar Rocket · Doomsday",
        "RktFireworks" to "Stellar Rocket · Fireworks",
        "RktFirstStep" to "Stellar Rocket · First Step",
        "RktFishingCat" to "Stellar Rocket · Fishing Cat",
        "RktFlowerPower" to "Stellar Rocket · Flower Power",
        "RktGreenJelly" to "Stellar Rocket · Green Jelly",
        "RktGunship" to "Stellar Rocket · Gunship",
        "RktHornet" to "Stellar Rocket · Hornet",
        "RktJetBike" to "Stellar Rocket · Jet Bike",
        "RktJewels" to "Stellar Rocket · Jewels",
        "RktKnowledge" to "Stellar Rocket · Knowledge",
        "RktLaika" to "Stellar Rocket · Laika",
        "RktLavaLamp" to "Stellar Rocket · Lava Lamp",
        "RktLittleJourney" to "Stellar Rocket · Little Journey",
        "RktLollipop" to "Stellar Rocket · Lollipop",
        "RktMalfunction" to "Stellar Rocket · Malfunction",
        "RktMegaDeath" to "Stellar Rocket · Mega Death",
        "RktMissionUranus" to "Stellar Rocket · Mission Uranus",
        "RktNeonFuel" to "Stellar Rocket · Neon Fuel",
        "RktNormandy" to "Stellar Rocket · Normandy",
        "RktNostromo" to "Stellar Rocket · Nostromo",
        "RktPencil" to "Stellar Rocket · Pencil",
        "RktPepelatz" to "Stellar Rocket · Pepelatz",
        "RktPlanetExpress" to "Stellar Rocket · Planet Express",
        "RktPoliceBox" to "Stellar Rocket · Police Box",
        "RktPopsicle" to "Stellar Rocket · Popsicle",
        "RktRocketPlush" to "Stellar Rocket · Rocket Plush",
        "RktRubySparkle" to "Stellar Rocket · Ruby Sparkle",
        "RktSilverRide" to "Stellar Rocket · Silver Ride",
        "RktSkyGhost" to "Stellar Rocket · Sky Ghost",
        "RktSoapBubbles" to "Stellar Rocket · Soap Bubbles",
        "RktSpaceBot" to "Stellar Rocket · Space Bot",
        "RktSpaceVeggie" to "Stellar Rocket · Space Veggie",
        "RktSquirrel" to "Stellar Rocket · Squirrel",
        "RktSubmarine" to "Stellar Rocket · Submarine",
        "RktTelegram" to "Stellar Rocket · Telegram",
        "RktToTheMoon" to "Stellar Rocket · To The Moon",
        "RktUnicorn" to "Stellar Rocket · Unicorn",
        "RktVintageToy" to "Stellar Rocket · Vintage Toy",
        "RktWormGun" to "Stellar Rocket · Worm Gun",
        "Classic" to "Durov’s Cap · Classic",
        "Aurora" to "Durov’s Cap · Aurora",
        "Neon" to "Durov’s Cap · Neon",
        "Shadow" to "Durov’s Cap · Shadow",
        "AzureGem" to "Heart Locket · Azure Gem",
        "999Karat" to "Precious Peach · 999 Karat",
        "BlueLagoon" to "Magic Potion · Blue Lagoon",
        "AquaAtoll" to "Loot Bag · Aqua Atoll",
        "EmoBoi" to "Plush Pepe · Emo Boi",
        "RedMenace" to "Plush Pepe · Red Menace",
        "ColdHeart" to "Plush Pepe · Cold Heart",
        "PinkGalaxy" to "Plush Pepe · Pink Galaxy",
        "Spectrum" to "Plush Pepe · Spectrum",
        "SteelFrog" to "Plush Pepe · Steel Frog",
        "PinkNeedle" to "Voodoo Doll · Pink Needle",
        "EmoCurse" to "Voodoo Doll · Emo Curse",
        "Vendetta" to "Voodoo Doll · Vendetta",
        "RoyalGold" to "Voodoo Doll · Royal Gold",
        "Toxicity" to "Voodoo Doll · Toxicity",
        "Doggfather" to "Snoop Dogg · Doggfather",
        "BlackDiamond" to "Snoop Dogg · Black Diamond",
        "Doberman" to "Snoop Dogg · Doberman",
        "ShowerCap" to "Snoop Dogg · Shower Cap",
        "PurpleHoodie" to "Snoop Dogg · Purple Hoodie",
        "Pierrot" to "Jester Hat · Pierrot",
        "HarleyQuinn" to "Jester Hat · Harley Quinn",
        "NeonNight" to "Jester Hat · Neon Night",
        "Bleached" to "Jester Hat · Bleached",
        "CourtJester" to "Jester Hat · Court Jester",
        "AppleDip" to "Ice Cream · Apple Dip",
        "CrudeOil" to "Ice Cream · Crude Oil",
        "Cyclone" to "Ice Cream · Cyclone",
        "Watermelon" to "Ice Cream · Watermelon",
        "Whisker" to "Ice Cream · Whisker",
        "Starlit" to "Ice Cream · Starlit",
        "TrioScoop" to "Ice Cream · Trio Scoop",
        "Amalgam" to "Plush Pepe · Amalgam",
        "TwoFace" to "Plush Pepe · Two Face",
        "RedPepple" to "Plush Pepe · Red Pepple",
        "FiftyShades" to "Plush Pepe · Fifty Shades",
        "Birmingham" to "Plush Pepe · Birmingham",
        "Barcelona" to "Plush Pepe · Barcelona",
        "Milano" to "Plush Pepe · Milano",
        "Frozen" to "Plush Pepe · Frozen",
        "CatCreeper" to "Scared Cat · Creeper",
        "CatGeckoCat" to "Scared Cat · Gecko Cat",
        "CatMentos" to "Scared Cat · Mentos",
        "CatNebula" to "Scared Cat · Nebula",
        "CatPepePaws" to "Scared Cat · Pepe Paws",
        "CatPurrrple" to "Scared Cat · Purrrple",
        "CatVirus" to "Scared Cat · Virus",
        "CatWeedcat" to "Scared Cat · Weedcat",
        "MoonCarvedGold" to "Moon Pendant · Carved Gold",
        "MoonDiamondTear" to "Moon Pendant · Diamond Tear",
        "MoonFrozenLight" to "Moon Pendant · Frozen Light",
        "MoonGlassRainbow" to "Moon Pendant · Glass Rainbow",
        "MoonGoldenMoon" to "Moon Pendant · Golden Moon",
        "CapFunTime" to "Durov’s Cap · Fun Time",
        "CapGoldrose" to "Durov’s Cap · Goldrose",
        "CapJetspin" to "Durov’s Cap · Jetspin",
        "CapPinkPop" to "Durov’s Cap · Pink Pop",
        "CapPinkieCap" to "Durov’s Cap · Pinkie Cap",
        "BearCowboy" to "Toy Bear · Cowboy",
        "BearDarkKnight" to "Toy Bear · Dark Knight",
        "BearDiamond" to "Toy Bear · Diamond",
        "BearDragonRuby" to "Toy Bear · Dragon Ruby",
        "BearGoldenCub" to "Toy Bear · Golden Cub",
        "BearLittlePepe" to "Toy Bear · Little Pepe",
        "BearLosMuertos" to "Toy Bear · Los Muertos",
        "BearMatrix" to "Toy Bear · Matrix",
        "BearNightCub" to "Toy Bear · Night Cub",
        "BearPanda" to "Toy Bear · Panda",
        "BearPinkDoodle" to "Toy Bear · Pink Doodle",
        "BearTiger" to "Toy Bear · Tiger",
        "BearWatermelon" to "Toy Bear · Watermelon",
        "PeachCaramelRed" to "Precious Peach · Caramel Red",
        "PeachIridescent" to "Precious Peach · Iridescent",
        "PeachPurePeach" to "Precious Peach · Pure Peach",
        "CakeBirthday" to "Homemade Cake · Birthday",
        "CakeChocolate" to "Homemade Cake · Chocolate",
        "CakeOceanWave" to "Homemade Cake · Ocean Wave",
        "SockCandyShop" to "Xmas Stocking · Candy Shop",
        "SockCircus" to "Xmas Stocking · Circus",
        "SockGoldMine" to "Xmas Stocking · Gold Mine",
        "SockKindergarten" to "Xmas Stocking · Kindergarten",
        "RamenBrothPack" to "Instant Ramen · Broth Pack",
        "SparkBrightFlare" to "Party Sparkler · Bright Flare",
        "SparkMidasParty" to "Party Sparkler · Midas Party",
        "BroomTokyoTorch" to "Flying Broom · Tokyo Torch",
        "CandleRedMelter" to "Eternal Candle · Red Melter",
        "CandleYellowGold" to "Eternal Candle · Yellow Gold",
        "ChimpGoldenMonkey" to "Jolly Chimp · Golden Monkey",
        "BdayGoldenAge" to "B-Day Candle · Golden Age",
        "BdayGoldenHour" to "B-Day Candle · Golden Hour",
        "IceCucumber" to "Ice Cream · Cucumber",
        "HatAlchemy" to "Witch Hat · Alchemy",
        "HatArctic" to "Witch Hat · Arctic",
        "HatBlackMagic" to "Witch Hat · Black Magic",
        "HatCandelabra" to "Witch Hat · Candelabra",
        "HatDragonfruit" to "Witch Hat · Dragonfruit",
        "HatMadWizard" to "Witch Hat · Mad Wizard",
        "HatMerlin" to "Witch Hat · Merlin",
        "HatPhantom" to "Witch Hat · Phantom",
        "HatPyromancy" to "Witch Hat · Pyromancy",
        "HatRainbow" to "Witch Hat · Rainbow",
        "HatUltraviolet" to "Witch Hat · Ultraviolet",
        "CaneDesigner" to "Candy Cane · Designer",
        "CaneGoldenJelly" to "Candy Cane · Golden Jelly",
        "CaneHologlow" to "Candy Cane · Hologlow",
        "CaneIceblink" to "Candy Cane · Iceblink",
        "CaneMythicCandy" to "Candy Cane · Mythic Candy",
        "CanePhantom" to "Candy Cane · Phantom",
        "CanePinkMango" to "Candy Cane · Pink Mango",
        "RideBloodRuby" to "Low Rider · Blood Ruby",
        "RideDeLorean" to "Low Rider · De Lorean",
        "RideFirstClass" to "Low Rider · First Class",
        "RideFlamingo" to "Low Rider · Flamingo",
        "RideGoldRush" to "Low Rider · Gold Rush",
        "RideGrasshopper" to "Low Rider · Grasshopper",
        "RideMoneyRider" to "Low Rider · Money Rider",
        "RideNeonPhantom" to "Low Rider · Neon Phantom",
        "RideSilverAngel" to "Low Rider · Silver Angel",
        "BGDogDominant" to "Resistance Dog · Dominant",
        "BGDogYinYang" to "Resistance Dog · Yin Yang",
        "BGDogDesignerDog" to "Resistance Dog · Designer Dog",
        "BGDogSatoshi" to "Resistance Dog · Satoshi",
        "BGDogGuardDog" to "Resistance Dog · Guard Dog",
        "BGDogAura" to "Resistance Dog · Aura",
        "BGDogIceWalker" to "Resistance Dog · Ice Walker",
        "BGDogElectricPurple" to "Resistance Dog · Electric Purple",
        "BGDogChrome" to "Resistance Dog · Chrome",
        "BGDogGrimReaper" to "Resistance Dog · Grim Reaper",
        "BGDogShortCircuit" to "Resistance Dog · Short Circuit",
        "BGDogGraffiti" to "Resistance Dog · Graffiti",
        "BGDogAnubis" to "Resistance Dog · Anubis",
        "BGDogBlackDiamond" to "Resistance Dog · Black Diamond",
        "BGDogVelour" to "Resistance Dog · Velour",
        "BGDogJustice" to "Resistance Dog · Justice",
        "BGDogInferno" to "Resistance Dog · Inferno",
        "BGDogAmethyst" to "Resistance Dog · Amethyst",
        "BGDogAngelic" to "Resistance Dog · Angelic",
        "BGDogMonument" to "Resistance Dog · Monument",
        "BGDogTheKing" to "Resistance Dog · The King",
        "BGDogVolcano" to "Resistance Dog · Volcano",
        "BGDogRebel" to "Resistance Dog · Rebel",
        "BGDogRuby" to "Resistance Dog · Ruby",
        "BGDogShadowStep" to "Resistance Dog · Shadow Step",
        "BGDogPinkCloud" to "Resistance Dog · Pink Cloud",
        "BGDogOutline" to "Resistance Dog · Outline",
        "BGDogViolentPink" to "Resistance Dog · Violent Pink",
        "BGDogEmerald" to "Resistance Dog · Emerald",
        "BGDogTitanium" to "Resistance Dog · Titanium",
        "BGDogCrystal" to "Resistance Dog · Crystal",
        "BGDogResisted" to "Resistance Dog · Resisted",
        "BGDogImposter" to "Resistance Dog · Imposter",
        "BGDogChosenOne" to "Resistance Dog · Chosen One",
        "BGDogMastermind" to "Resistance Dog · Mastermind",
        "BGDogLoki" to "Resistance Dog · Loki",
        "BGDogCosaNostra" to "Resistance Dog · Cosa Nostra",
        "BGDogChineseDragon" to "Resistance Dog · Chinese Dragon",
        "BGDogEncrypted" to "Resistance Dog · Encrypted",
        "BGDogSalvador" to "Resistance Dog · Salvador",
        "BGDogKamina" to "Resistance Dog · Kamina",
        "BGDogAdamant" to "Resistance Dog · Adamant",
        "BGMoodJetpack" to "Mood Pack · Jetpack",
        "BGMoodProtonPack" to "Mood Pack · Proton Pack",
        "BGMoodNetWorth" to "Mood Pack · Net Worth",
        "BGMoodPepeUnleashed" to "Mood Pack · Pepe Unleashed",
        "BGMoodBattleRoyale" to "Mood Pack · Battle Royale",
        "BGMoodTravelDuck" to "Mood Pack · Travel Duck",
        "BGMoodGoldenDragon" to "Mood Pack · Golden Dragon",
        "BGMoodLaikaDog" to "Mood Pack · Laika Dog",
        "BGMoodJollyRoger" to "Mood Pack · Jolly Roger",
        "BGMoodLadyArcana" to "Mood Pack · Lady Arcana",
        "BGMoodVoidBeast" to "Mood Pack · Void Beast",
        "BGMoodNezuko" to "Mood Pack · Nezuko",
        "BGMoodMoonPower" to "Mood Pack · Moon Power",
        "BGMoodInfernalGoat" to "Mood Pack · Infernal Goat",
        "BGMoodVIPPass" to "Mood Pack · VIP Pass",
        "BGMoodRubyHeart" to "Mood Pack · Ruby Heart",
        "BGMoodRareDrop" to "Mood Pack · Rare Drop",
        "BGMoodCrystalScarab" to "Mood Pack · Crystal Scarab",
        "BGMoodRoadRebel" to "Mood Pack · Road Rebel",
        "BGMoodFluffyMonster" to "Mood Pack · Fluffy Monster",
        "BGMoodBankVault" to "Mood Pack · Bank Vault",
        "BGMoodEmoPhase" to "Mood Pack · Emo Phase",
        "BGMoodTurtleShell" to "Mood Pack · Turtle Shell",
        "BGMoodPlushShark" to "Mood Pack · Plush Shark",
        "BGMoodWanderer" to "Mood Pack · Wanderer",
        "BGMoodDavyJones" to "Mood Pack · Davy Jones",
        "BGMoodRockandRoll" to "Mood Pack · Rock and Roll",
        "BGMoodPaladin" to "Mood Pack · Paladin",
        "BGMoodGingerbread" to "Mood Pack · Gingerbread",
        "BGMoodFireShow" to "Mood Pack · Fire Show",
        "BGMoodMasterAngler" to "Mood Pack · Master Angler",
        "BGMoodFastCourier" to "Mood Pack · Fast Courier",
        "BGMoodMovieNight" to "Mood Pack · Movie Night",
        "BGMoodRodeoKing" to "Mood Pack · Rodeo King",
        "BGMoodAquarium" to "Mood Pack · Aquarium",
        "BGMoodStriker" to "Mood Pack · Striker",
        "BGMoodFashionista" to "Mood Pack · Fashionista",
        "BGMoodFallout" to "Mood Pack · Fallout",
        "BGMoodGrandSlam" to "Mood Pack · Grand Slam",
        "BGSnakeBlackMamba" to "Pet Snake · Black Mamba",
        "BGSnakeRainbow" to "Pet Snake · Rainbow",
        "BGSnakeNekoSan" to "Pet Snake · Neko-San",
        "BGSnakeNimbus" to "Pet Snake · Nimbus",
        "BGSnakeDragon" to "Pet Snake · Dragon",
        "BGSnakePureGold" to "Pet Snake · Pure Gold",
        "BGSnakeSketchy" to "Pet Snake · Sketchy",
        "BGSnakeBanana" to "Pet Snake · Banana",
        "BGSnakeConfused" to "Pet Snake · Confused",
        "BGSnakeHooded" to "Pet Snake · Hooded",
        "BGSnakeSweetDreams" to "Pet Snake · Sweet Dreams",
        "BGSnakeFlushedAway" to "Pet Snake · Flushed Away",
        "BGSnakeJungle" to "Pet Snake · Jungle",
        "BGSnakeBeerMamba" to "Pet Snake · Beer Mamba",
        "BGSnakeRainyDay" to "Pet Snake · Rainy Day",
        "BGSnakeCherryBomb" to "Pet Snake · Cherry Bomb",
        "BGSnakeRainforest" to "Pet Snake · Rainforest",
        "BGSnakeTheDeceiver" to "Pet Snake · The Deceiver",
        "BGSnakeFroggy" to "Pet Snake · Froggy",
        "BGSnakeDalmatian" to "Pet Snake · Dalmatian",
        "BGSnakeZombie" to "Pet Snake · Zombie",
        "BGSnakeVenomous" to "Pet Snake · Venomous",
        "BGSnakeKingCobra" to "Pet Snake · King Cobra",
        "BGSnakeLollipop" to "Pet Snake · Lollipop",
        "BGSnakeYaaaaaay" to "Pet Snake · Yaaaaaay!",
        "BGSnakeFastFood" to "Pet Snake · Fast Food",
        "BGSnakeMojito" to "Pet Snake · Mojito",
        "BGSnakeWiggly" to "Pet Snake · Wiggly",
        "BGSnakeGoofyTwins" to "Pet Snake · Goofy Twins",
        "BGSnakeDeadline" to "Pet Snake · Deadline",
        "BGSnakePortal" to "Pet Snake · Portal",
        "BGSnakeSunflower" to "Pet Snake · Sunflower",
        "BGSnakeSantasHelper" to "Pet Snake · Santa’s Helper",
        "BGSnakeDomination" to "Pet Snake · Domination",
        "BGSnakeSpicyWings" to "Pet Snake · Spicy Wings",
        "BGSnakeChampagne" to "Pet Snake · Champagne",
        "BGSnakeColdBlooded" to "Pet Snake · Cold-Blooded",
        "BGSnakeSpooky" to "Pet Snake · Spooky",
        "BGSnakeTempest" to "Pet Snake · Tempest",
        "BGSnakeHisssmas" to "Pet Snake · Hisssmas",
        "BGSnakeDobby" to "Pet Snake · Dobby",
        "BGSnakeLibertarian" to "Pet Snake · Libertarian",
        "BGSnakePoopsicle" to "Pet Snake · Poopsicle",
        "BGSnakePinkBunny" to "Pet Snake · Pink Bunny",
        "BGSnakeSnakeyMouse" to "Pet Snake · Snakey Mouse",
        "BGSnakeMistletoe" to "Pet Snake · Mistletoe",
        "BGSnakeSoapBubble" to "Pet Snake · Soap Bubble",
        "BGSnakeAutumn" to "Pet Snake · Autumn",
        "BGSnakeSourBites" to "Pet Snake · Sour Bites",
        "BGSnakePinkLeo" to "Pet Snake · Pink Leo",
        "BGSnakeLuminous" to "Pet Snake · Luminous",
        "BGSnakeSherlock" to "Pet Snake · Sherlock",
        "BGSnakeLavaViper" to "Pet Snake · Lava Viper",
        "BGSnakeDracula" to "Pet Snake · Dracula",
        "BGSnakeAlbino" to "Pet Snake · Albino",
        "BGSnakeWaterSnake" to "Pet Snake · Water Snake",
        "BGSnakePartyPopper" to "Pet Snake · Party Popper",
        "BGSnakeCoffee" to "Pet Snake · Coffee!",
        "BGSnakeDurovsCap" to "Pet Snake · Durov’s Cap",
        "BGSnakeCrayon" to "Pet Snake · Crayon",
        "BGCigarMushizzle" to "Snoop Cigar · Mushizzle",
        "BGCigarTheKing" to "Snoop Cigar · The King",
        "BGCigarAngelDust" to "Snoop Cigar · Angel Dust",
        "BGCigarIcePrince" to "Snoop Cigar · Ice Prince",
        "BGCigarBakedBeats" to "Snoop Cigar · Baked Beats",
        "BGCigarCartoonRoll" to "Snoop Cigar · Cartoon Roll",
        "BGCigarRoyalty" to "Snoop Cigar · Royalty",
        "BGCigarSnooperman" to "Snoop Cigar · Snooperman",
        "BGCigarCrystal" to "Snoop Cigar · Crystal",
        "BGCigarMirage" to "Snoop Cigar · Mirage",
        "BGCigarHerbalist" to "Snoop Cigar · Herbalist",
        "BGCigarTripleShot" to "Snoop Cigar · Triple Shot",
        "BGCigarSnoopsPipe" to "Snoop Cigar · Snoop’s Pipe",
        "BGCigarHighway" to "Snoop Cigar · Highway",
        "BGCigarEurotrip" to "Snoop Cigar · Eurotrip",
        "BGCigarPuffPuffPass" to "Snoop Cigar · Puff Puff Pass",
        "BGCigarCalifornia" to "Snoop Cigar · California",
        "BGCigarJadeFade" to "Snoop Cigar · Jade Fade",
        "BGCigarDollaRolla" to "Snoop Cigar · Dolla Rolla",
        "BGCigarHotStuff" to "Snoop Cigar · Hot Stuff",
        "BGCigarHyperdrive" to "Snoop Cigar · Hyperdrive",
        "BGCigarSmokeDogg" to "Snoop Cigar · Smoke Dogg",
        "BGCigarOldSchool" to "Snoop Cigar · Old School",
        "BGCigarSnoopDoggy" to "Snoop Cigar · Snoop Doggy",
        "BGCigarRecordLabel" to "Snoop Cigar · Record Label",
        "BGCigarSnoopRing" to "Snoop Cigar · Snoop Ring",
        "BGCigarInfinityStoned" to "Snoop Cigar · Infinity Stoned",
        "BGCigarHappyFace" to "Snoop Cigar · Happy Face",
        "BGCigarSurprise" to "Snoop Cigar · Surprise",
        "BGCigarSoulPlane" to "Snoop Cigar · Soul Plane",
        "BGCigarDebutAlbum" to "Snoop Cigar · Debut Album",
        "BGCigarCabbageRoll" to "Snoop Cigar · Cabbage Roll",
        "BGCigarMeteorImpact" to "Snoop Cigar · Meteor Impact",
        "BGCigarSpaceWrap" to "Snoop Cigar · Space Wrap",
        "BGCigarSmokeSway" to "Snoop Cigar · Smoke Sway",
        "BGCigarHotRod" to "Snoop Cigar · Hot Rod",
        "BGCigarVinylVibes" to "Snoop Cigar · Vinyl Vibes",
        "BGCigarBandana" to "Snoop Cigar · Bandana",
        "BGCigarLionKing" to "Snoop Cigar · Lion King",
        "BGCigarDoggystyle" to "Snoop Cigar · Doggystyle",
        "BGCigarSmokeNukem" to "Snoop Cigar · Smoke Nukem",
        "BGCigarSnoopGraffiti" to "Snoop Cigar · Snoop Graffiti",
        "BGCigarRasta" to "Snoop Cigar · Rasta",
        "BGCigarRapBattle" to "Snoop Cigar · Rap Battle",
        "BGCigarAmerica" to "Snoop Cigar · America",
        "BGCigarCharmedRoll" to "Snoop Cigar · Charmed Roll",
        "BGCigarStargazer" to "Snoop Cigar · Stargazer",
        "BGCigarFunkDunk" to "Snoop Cigar · Funk Dunk",
        "BGCigarGildedCopper" to "Snoop Cigar · Gilded Copper",
        "BGCigarRubyDoobie" to "Snoop Cigar · Ruby Doobie",
        "BGTopMegawatt" to "Top Hat · Megawatt",
        "BGTopCelestial" to "Top Hat · Celestial",
        "BGTopPerformer" to "Top Hat · Performer",
        "BGTopWitchDoctor" to "Top Hat · Witch Doctor",
        "BGTopAbracadabra" to "Top Hat · Abracadabra",
        "BGTopHatToss" to "Top Hat · Hat Toss",
        "BGTopConstable" to "Top Hat · Constable",
        "BGTopPixelPerfect" to "Top Hat · Pixel Perfect",
        "BGTopHypnosis" to "Top Hat · Hypnosis",
        "BGTopLucifer" to "Top Hat · Lucifer",
        "BGTopTreeStump" to "Top Hat · Tree Stump",
        "BGTopSolarSystem" to "Top Hat · Solar System",
        "BGTopEdison" to "Top Hat · Edison",
        "BGTopPrestige" to "Top Hat · Prestige",
        "BGTopPickleJar" to "Top Hat · Pickle Jar",
        "BGTopGlamSafari" to "Top Hat · Glam Safari",
        "BGTopBlackjack" to "Top Hat · Blackjack",
        "BGTopGreenStars" to "Top Hat · Green Stars",
        "BGTopRomantic" to "Top Hat · Romantic",
        "BGTopSceleritasFel" to "Top Hat · Sceleritas Fel",
        "BGTopSteampunk" to "Top Hat · Steampunk",
        "BGTopChronos" to "Top Hat · Chronos",
        "BGTopIsItCake" to "Top Hat · Is It Cake?",
        "BGTopBrainiac" to "Top Hat · Brainiac",
        "BGTopAlienInvasion" to "Top Hat · Alien Invasion",
        "BGTopAntiquity" to "Top Hat · Antiquity",
        "BGTopMrWhiskers" to "Top Hat · Mr. Whiskers",
        "BGTopHippie" to "Top Hat · Hippie",
        "BGTopBubbleTop" to "Top Hat · Bubble Top",
        "BGTopPinkBunny" to "Top Hat · Pink Bunny",
        "BGTopGreyGatsby" to "Top Hat · Grey Gatsby",
        "BGTopSubmarine" to "Top Hat · Submarine",
        "BGTopSnowstorm" to "Top Hat · Snowstorm",
        "BGTopPolygon" to "Top Hat · Polygon",
        "BGTopDairyDandy" to "Top Hat · Dairy Dandy",
        "BGTopAtlantis" to "Top Hat · Atlantis",
        "BGTopMadHatter" to "Top Hat · Mad Hatter",
        "BGPopPumpkinLatte" to "Lol Pop · Pumpkin Latte",
        "BGPopComicCrunch" to "Lol Pop · Comic Crunch",
        "BGPopLiquidLime" to "Lol Pop · Liquid Lime",
        "BGPopCelestia" to "Lol Pop · Celestia",
        "BGPopGlowstick" to "Lol Pop · Glowstick",
        "BGPopPlasticIce" to "Lol Pop · Plastic Ice",
        "BGPopAndromeda" to "Lol Pop · Andromeda",
        "BGPopPortablePop" to "Lol Pop · Portable Pop",
        "BGPopPinkFoil" to "Lol Pop · Pink Foil",
        "BGPopCookieDip" to "Lol Pop · Cookie Dip",
        "BGPopSatellite" to "Lol Pop · Satellite",
        "BGPopSoapBubbles" to "Lol Pop · Soap Bubbles",
        "BGPopJinxed" to "Lol Pop · Jinxed",
        "BGPopMagicWand" to "Lol Pop · Magic Wand",
        "BGPopNostalgia" to "Lol Pop · Nostalgia",
        "BGPopHollywood" to "Lol Pop · Hollywood",
        "BGPopShockWave" to "Lol Pop · Shock Wave",
        "BGPopHeartPop" to "Lol Pop · Heart Pop",
        "BGPopBlueGoo" to "Lol Pop · Blue Goo",
        "BGPopPumpkin" to "Lol Pop · Pumpkin",
        "BGPopRisingStar" to "Lol Pop · Rising Star",
        "BGPopBloodEmber" to "Lol Pop · Blood Ember",
        "BGPopCrystalComet" to "Lol Pop · Crystal Comet",
        "BGPopCosmicGreen" to "Lol Pop · Cosmic Green",
        "BGPopGoldStar" to "Lol Pop · Gold Star",
        "BGPopSweetheart" to "Lol Pop · Sweetheart",
        "BGPopIcyTouch" to "Lol Pop · Icy Touch",
        "BGPopWatermelon" to "Lol Pop · Watermelon",
        "BGPopRosebud" to "Lol Pop · Rosebud",
        "BGPopDoodleArt" to "Lol Pop · Doodle Art",
        "BGPopRedShift" to "Lol Pop · Red Shift",
        "BGPopDarkSky" to "Lol Pop · Dark Sky",
        "BGPopRomance" to "Lol Pop · Romance",
        "BGPopSailorMoon" to "Lol Pop · Sailor Moon",
        "BGPopLagoon" to "Lol Pop · Lagoon",
        "BGPopMilkyWay" to "Lol Pop · Milky Way",
        "BGPopLoveBubbles" to "Lol Pop · Love Bubbles",
        "BGPopBloodSucker" to "Lol Pop · Blood Sucker",
        "BGPopDarkPortal" to "Lol Pop · Dark Portal",
        "BGPopMortalSin" to "Lol Pop · Mortal Sin",
        "BGPopHexedHelix" to "Lol Pop · Hexed Helix",
        "BGPopFireVortex" to "Lol Pop · Fire Vortex",
        "BGPopCobweb" to "Lol Pop · Cobweb",
        "BGPopGoldenAmber" to "Lol Pop · Golden Amber",
        "BGPopIcicle" to "Lol Pop · Icicle",
        "BGPopEinstein" to "Lol Pop · Einstein",
        "BGPopSickLeave" to "Lol Pop · Sick Leave",
        "BGPopWonkaBerry" to "Lol Pop · Wonka Berry",
        "BGPopAngelina" to "Lol Pop · Angelina",
        "BGPopCrystalline" to "Lol Pop · Crystalline",
        "BGPopJollyRoger" to "Lol Pop · Jolly Roger",
        "B8AstralShardBlackDiamond" to "Astral Shard · Black Diamond",
        "B8AstralShardEmerald" to "Astral Shard · Emerald",
        "B8AstralShardRedRuby" to "Astral Shard · Red Ruby",
        "B8AstralShardSapphire" to "Astral Shard · Sapphire",
        "B8AstralShardWhiteOpal" to "Astral Shard · White Opal",
        "B8DiamondRingFirestorm" to "Diamond Ring · Firestorm",
        "B8DiamondRingNeonChrome" to "Diamond Ring · Neon Chrome",
        "B8DiamondRingOceanGem" to "Diamond Ring · Ocean Gem",
        "B8DiamondRingPinkDiamond" to "Diamond Ring · Pink Diamond",
        "B8DiamondRingRainbow" to "Diamond Ring · Rainbow",
        "B8EternalRoseAuroraVeil" to "Eternal Rose · Aurora Veil",
        "B8EternalRoseGoldenShine" to "Eternal Rose · Golden Shine",
        "B8EternalRoseIceArtifact" to "Eternal Rose · Ice Artifact",
        "B8EternalRoseMidnightGlow" to "Eternal Rose · Midnight Glow",
        "B8EternalRosePurpleBloom" to "Eternal Rose · Purple Bloom",
        "B8SwissWatchBlueDaytona" to "Swiss Watch · Blue Daytona",
        "B8SwissWatchGoldBand" to "Swiss Watch · Gold Band",
        "B8SwissWatchIcedOut" to "Swiss Watch · Iced Out",
        "B8SwissWatchOuterSpace" to "Swiss Watch · Outer Space",
        "B8SwissWatchRoyalPurple" to "Swiss Watch · Royal Purple",
        "N26BondedRingAstroSilver" to "Bonded Ring · Astro Silver",
        "N26BondedRingBlackHole" to "Bonded Ring · Black Hole",
        "N26BondedRingFireball" to "Bonded Ring · Fireball",
        "N26BondedRingNeonPulse" to "Bonded Ring · Neon Pulse",
        "N26BondedRingRainbowHalo" to "Bonded Ring · Rainbow Halo",
        "N26CrystalBallNebula" to "Crystal Ball · Nebula",
        "N26CrystalBallRainbow" to "Crystal Ball · Rainbow",
        "N26CrystalBallPinkChess" to "Crystal Ball · Pink Chess",
        "N26CrystalBallGhosted" to "Crystal Ball · Ghosted",
        "N26CrystalBallSilver" to "Crystal Ball · Silver",
        "N26EvilEyeBlueFlame" to "Evil Eye · Blue Flame",
        "N26EvilEyeDarkSecret" to "Evil Eye · Dark Secret",
        "N26EvilEyeDeepPurple" to "Evil Eye · Deep Purple",
        "N26EvilEyeIceSight" to "Evil Eye · Ice Sight",
        "N26EvilEyeGoldenGleam" to "Evil Eye · Golden Gleam",
        "N26HangingStarAurora" to "Hanging Star · Aurora",
        "N26HangingStarCosmicBlue" to "Hanging Star · Cosmic Blue",
        "N26HangingStarCrystalline" to "Hanging Star · Crystalline",
        "N26HangingStarGoldStar" to "Hanging Star · Gold Star",
        "N26HangingStarRainbow" to "Hanging Star · Rainbow",
        "N26JellyBunnyBlueGlaze" to "Jelly Bunny · Blue Glaze",
        "N26JellyBunnyBlueSwirl" to "Jelly Bunny · Blue Swirl",
        "N26JellyBunnyFrosted" to "Jelly Bunny · Frosted",
        "N26JellyBunnyFirefruit" to "Jelly Bunny · Firefruit",
        "N26JellyBunnySkyberry" to "Jelly Bunny · Skyberry",
        "N26LovePotionDiamonds" to "Love Potion · Diamonds",
        "N26LovePotionOceanGlow" to "Love Potion · Ocean Glow",
        "N26LovePotionRubyEssence" to "Love Potion · Ruby Essence",
        "N26LovePotionMoltenGold" to "Love Potion · Molten Gold",
        "N26LovePotionStarryNight" to "Love Potion · Starry Night",
        "N26SakuraFlowerFireBloom" to "Sakura Flower · Fire Bloom",
        "N26SakuraFlowerCrimsonia" to "Sakura Flower · Crimsonia",
        "N26SakuraFlowerAzure" to "Sakura Flower · Azure",
        "N26SakuraFlowerMorningSun" to "Sakura Flower · Morning Sun",
        "N26SakuraFlowerFlameris" to "Sakura Flower · Flameris",
        "N26SignetRingBlackOpal" to "Signet Ring · Black Opal",
        "N26SignetRingRoseGold" to "Signet Ring · Rose Gold",
        "N26SignetRingGoldenPearl" to "Signet Ring · Golden Pearl",
        "N26SignetRingEmerald" to "Signet Ring · Emerald",
        "N26SignetRingBluedSteel" to "Signet Ring · Blued Steel",
        "N26SnowGlobeCrimsonCabin" to "Snow Globe · Crimson Cabin",
        "N26SnowGlobeNightSnow" to "Snow Globe · Night Snow",
        "N26SnowGlobeOceanOasis" to "Snow Globe · Ocean Oasis",
        "N26SnowGlobeSkyTerrace" to "Snow Globe · Sky Terrace",
        "N26SnowGlobeSilverFrost" to "Snow Globe · Silver Frost",
    )
val series = designs.keys.groupBy { designs.getValue(it).substringBefore(" · ") }
internal val retiredModels = setOf(
    "TorchSolar",
    "TorchFrost",
    "TorchDrake",
    "TorchSkull",
    "TorchMoon",
    "TorchHeart",
    "PonyAster",
    "PonyPearl",
    "PonyJade",
    "IvorySmile",
    "GoldenNight",
    "KitsuneFlame",
    "PunkPack",
    "KittyPack",
    "OrbitPack",
    "KittyCone",
    "ChocoEyes",
    "PartyGhost",
)
val backdrops =
    linkedMapOf(
        "Black" to 0xFF171819,
        "Onyx_Black" to 0xFF43474A,
        "Midnight_Blue" to 0xFF284979,
        "Dark_Lilac" to 0xFF785294,
        "Gunmetal" to 0xFF536675,
        "Emerald" to 0xFF288968,
        "Sapphire" to 0xFF354D9E,
        "Burgundy" to 0xFF832C47,
        "Cyberpunk" to 0xFFBD2F93,
        "Pure_Gold" to 0xFFAB7E21,
    )
val motifs =
    listOf("Crown", "Diamond", "Planet", "Star", "Sparks", "Heart", "Cap", "All-Seeing_Eye")

fun pretty(s: String) = s.replace('_', ' ')

private object Gallery {
    private const val base =
        "https://raw.githubusercontent.com/sendboc/Gifts-Assets/b17b2072f0d760b29aba2ce5b6ad502e0a4ac44b/"
    private val http = OkHttpClient.Builder().followRedirects(false).build()
    private val bitmaps = LruCache<String, ImageBitmap>(24)
    private val limit = Semaphore(4)
    private val locks = Array(17) { kotlinx.coroutines.sync.Semaphore(1) }
    @Volatile private var manifest: Obj? = null

    suspend fun get(ctx: Context, key: String): ImageBitmap? =
        withContext(Dispatchers.IO) {
            if (key.isBlank()) return@withContext null
            locks[(key.hashCode().ushr(1)) % locks.size].withPermit {
                bitmaps.get(key)?.let {
                    return@withContext it
                }
                if (key in designs) {
                    return@withContext limit.withPermit {
                        val composition = requireNotNull(ModelMotion.get(ctx, key))
                        val preview = android.graphics.Bitmap.createBitmap(256, 256, android.graphics.Bitmap.Config.ARGB_8888)
                        val drawable = com.airbnb.lottie.LottieDrawable()
                        drawable.setComposition(composition)
                        drawable.setBounds(0, 0, 256, 256)
                        drawable.progress = 0f
                        drawable.draw(android.graphics.Canvas(preview))
                        preview.asImageBitmap().also { bitmaps.put(key, it) }
                    }
                }
                val index =
                    manifest
                        ?: Obj(
                                ctx.assets.open("gallery.json").bufferedReader().use {
                                    it.readText()
                                }
                            )
                            .also { manifest = it }
                val regular = regularGifts[key]
                val row = regular?.let { obj("sha256" to it.sha, "size" to it.bytes) }
                    ?: index.optJSONObject(key) ?: return@withContext null
                val file = File(ctx.cacheDir, "gift-" + row.s("sha256"))
                val bytes =
                    if (key in specialKeys) ctx.assets.open("special23/$key.webp").use { it.readBytes() }
                    else if (
                        (regular != null || key in designs) && ctx.assets.list("models")?.contains("$key.png") == true
                    )
                        ctx.assets.open("models/$key.png").use { it.readBytes() }
                    else if (file.isFile) file.readBytes()
                    else
                        limit.withPermit {
                            val document = row.s("document")
                            val url = if (regular != null) "https://api.changes.tg/original/${regular.original}.png"
                            else if (document.isNotEmpty() && document.all { it in '0'..'9' })
                                "https://api.changes.tg/document/$document.png"
                            else base.toHttpUrlSafe(row.s("path"))
                            http.newCall(Request.Builder().url(url).build()).execute().use { res ->
                                require(res.isSuccessful)
                                val body = requireNotNull(res.body)
                                val n = row.getInt("size")
                                require(n in 1..2000000)
                                val source = body.source()
                                require(!source.request(n.toLong() + 1))
                                source.readByteArray(n.toLong())
                            }
                        }
                val hash =
                    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
                        "%02x".format(it)
                    }
                if (hash != row.s("sha256")) {
                    file.delete()
                    return@withContext null
                }
                if (!file.exists() && regular==null && key !in designs) runCatching { file.writeBytes(bytes) }
                val opts =
                    BitmapFactory.Options().apply {
                        inSampleSize = if (key in motifs) 8 else if (regular != null) 4 else if (key in designs) 2 else 1
                    }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()?.also {
                    bitmaps.put(key, it)
                }
            }
        }

    private fun String.toHttpUrlSafe(path: String) =
        this + path.replace(" ", "%20").replace("'", "%27") + ".png"
}

@Composable
internal fun imageLayer(key: String): ImageBitmap? {
    val app = LocalContext.current.applicationContext
    var image by remember(key) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(key) { image = runCatching { Gallery.get(app, key) }.getOrNull() }
    return image
}

@Composable
fun Backdrop(bg: String, pattern: String, chat: Boolean = false) {
    val texture = imageLayer(bg)
    val symbol = imageLayer(pattern)
    val center = Color(backdrops[bg] ?: 0xFF44484B)
    Box(
        Modifier.fillMaxSize().background(Brush.radialGradient(listOf(center, Color(0xFF080910))))
    ) {
        texture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Canvas(Modifier.fillMaxSize()) {
            val spacing = if (chat) 68.dp.toPx() else size.minDimension / 3.2f
            if (spacing <= 0f) return@Canvas
            val side = (spacing * 0.49f).toInt().coerceAtLeast(1)
            for (row in 0..(size.height / spacing).toInt() + 1) {
                for (col in -1..(size.width / spacing).toInt() + 1) {
                    val x = spacing * (col + (row % 2) * 0.5f + 0.12f)
                    val y = row * spacing + spacing * 0.12f
                    if (symbol != null)
                        drawImage(
                            symbol,
                            dstOffset = IntOffset(x.toInt(), y.toInt()),
                            dstSize = IntSize(side, side),
                            alpha = if (chat) 0.1f else 0.16f,
                            colorFilter = ColorFilter.tint(Color.White),
                        )
                    else
                        drawCircle(
                            Color.White.copy(alpha = .12f),
                            spacing * .045f,
                            androidx.compose.ui.geometry.Offset(x, y),
                        )
                }
            }
        }
        if (chat) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .18f)))
    }
}

@Composable
fun Art(i: Obj, large: Boolean = false, square: Boolean = false) {
    val code = i.s("art")
    val regular = regularGifts[code]
    if (regular != null) {
        Box((if (square) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(if (large) 190.dp else 130.dp))
            .clip(soft).background(MaterialTheme.colorScheme.surface),contentAlignment = Alignment.Center) {
            val image = imageLayer(code)
            if (image != null) Image(image,regular.title,Modifier.fillMaxSize(.82f)) else Text(regular.title)
        }
        return
    }
    val model = code in designs
    val pic = if (model) imageLayer(code) else null
    Box(
        (if (square) Modifier.fillMaxSize()
            else Modifier.fillMaxWidth().height(if (large) 214.dp else 144.dp))
            .clip(soft),
        contentAlignment = Alignment.Center,
    ) {
        Backdrop(i.s("backdrop").ifEmpty { "Onyx_Black" }, i.s("pattern").ifEmpty { "Star" })
        if (pic != null) Image(pic, designs[code], Modifier.fillMaxSize(if (square) .79f else .88f))
        else if (model)
            Text(
                designs.getValue(code).replace(" · ", "\n"),
                Modifier.padding(12.dp),
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        else
            Text(
                code,
                Modifier.padding(8.dp),
                fontWeight = FontWeight.Bold,
                fontSize =
                    when {
                        code.length > 10 -> 14.sp
                        code.length > 4 -> 22.sp
                        else -> 34.sp
                    },
                color = Color.White,
            )
        if (i.s("edition") != "")
            Text(
                "#" + i.s("edition"),
                Modifier.align(Alignment.TopEnd)
                    .padding(6.dp)
                    .background(Color(0x99000000), soft)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
    }
}

@Composable
fun WallpaperSettings(vm: Model) {
    Sheet {
        Title("Фон чатов")
        if (vm.wallpaper != "")
            Box(Modifier.fillMaxWidth().height(100.dp).clip(soft)) {
                Backdrop(vm.wallpaper, vm.motif, true)
            }
        val colors = listOf("По теме") + backdrops.keys.map(::pretty)
        Chips(colors, pretty(vm.wallpaper).ifEmpty { "По теме" }) {
            vm.wallpaper = if (it == "По теме") "" else it.replace(' ', '_')
            vm.net.prefs.edit().putString("wallpaper", vm.wallpaper).apply()
        }
        if (vm.wallpaper != "")
            Chips(motifs.map(::pretty), pretty(vm.motif)) {
                vm.motif = it.replace(' ', '_')
                vm.net.prefs.edit().putString("motif", vm.motif).apply()
            }
        Note("Изображения загружаются с GitHub при первом просмотре.")
    }
}
