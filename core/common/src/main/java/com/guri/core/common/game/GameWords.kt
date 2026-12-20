package com.guri.core.common.game

/**
 * Words the drawer chooses from: things a child can draw and guess, letters and spaces only
 * (a guess is compared after [GuessGame.normalize], which keeps only those).
 */
object GameWords {
    val ALL: List<String> = listOf(
        "apple", "banana", "cherry", "grapes", "lemon", "pear", "pineapple", "strawberry", "watermelon",
        "carrot", "pizza", "cake", "cookie", "ice cream", "sandwich", "donut", "cupcake", "egg", "cheese",
        "popcorn", "cat", "dog", "fish", "bird", "rabbit", "horse", "cow", "pig", "sheep", "duck", "elephant",
        "giraffe", "lion", "tiger", "monkey", "snake", "turtle", "frog", "butterfly", "spider", "penguin",
        "owl", "shark", "whale", "octopus", "snail", "bee", "ant", "crab", "dinosaur", "house", "castle",
        "tent", "bridge", "tower", "lighthouse", "igloo", "church", "school", "barn", "car", "bus", "train",
        "airplane", "rocket", "bicycle", "boat", "ship", "tractor", "helicopter", "sun", "moon", "star",
        "cloud", "rainbow", "rain", "snowman", "tree", "flower", "mountain", "volcano", "island", "beach",
        "river", "cactus", "leaf", "mushroom", "fire", "lightning", "wave", "ball", "kite", "balloon",
        "robot", "doll", "drum", "guitar", "piano", "trumpet", "teddy bear", "hat", "shoe", "sock", "glasses",
        "crown", "umbrella", "backpack", "dress", "shirt", "scarf", "clock", "key", "lamp", "chair", "table",
        "bed", "door", "window", "ladder", "bucket", "book", "pencil", "scissors", "camera", "phone",
        "television", "computer", "candle", "gift", "envelope", "spoon", "fork", "cup", "teapot", "bottle",
        "basket", "broom", "hammer", "toothbrush", "mirror", "heart", "smile", "ghost", "dragon", "mermaid",
        "pirate", "wizard", "angel", "king", "queen", "football", "basketball", "tennis", "skateboard",
        "swing", "slide", "sandcastle", "treasure", "map", "anchor"
    )
}
