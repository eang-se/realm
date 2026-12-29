package org.eang.realm.ui.yiyou

import org.eang.realm.R
import org.eang.realm.data.model.GameCategory
import org.eang.realm.data.model.GameItem

enum class Controls(val title: String, val actions: List<String>) {
    WEB("网页原生手柄", emptyList()),
    TOUCH("触屏", emptyList()),
    RPG("方向键 + Z / X / C", listOf("Esc", "Enter", "Space", "C", "X", "Z")),
    SHOOT("方向键 + 低速键", listOf("Esc", "Enter", "C", "Shift", "X", "Z")),
    WASD("WASD + 动作键", listOf("Esc", "E", "R", "Shift", "Space", "Enter")),
    STRATEGY("方向键 + 策略快捷键", listOf("Esc", "Enter", "Tab", "S", "A", "Space"))
}

data class GameProfile(val controls: Controls, val hint: String)

fun GameItem.profile(): GameProfile = when (id) {
    "cubk_undertale", "cubk_deltarune" -> GameProfile(Controls.RPG, "方向键移动，Z 确认，X 取消或加速，C 打开菜单。")
    "cubk_th06" -> GameProfile(Controls.SHOOT, "按住 Z 射击，Shift 低速移动，X 释放符卡。支持多键同时按下。")
    "cubk_ra2" -> GameProfile(Controls.STRATEGY, "点按选择单位，方向键移动视野，S 停止，A 攻击。")
    "cubk_katanazero", "cubk_oneshot" -> GameProfile(Controls.WASD, "使用 WASD 移动，点按画面交互。可切换方向键方案。")
    "cubk_pvz" -> GameProfile(Controls.TOUCH, "点选植物，再点草坪种下。点按阳光收集，横屏可看完整草坪。")
    "cubk_slaythespire" -> GameProfile(Controls.TOUCH, "从手牌拖向目标出牌，长按卡牌查看详情。")
    "cubk_mindustry", "cubk_rustedwarfare", "cubk_plagueinc", "cubk_rebel" ->
        GameProfile(Controls.TOUCH, "点按地图操作，拖动浏览。需要快捷键时可在控制台开启手柄。")
    else -> when {
        needsGamepad -> GameProfile(Controls.RPG, "方向键移动，Z / X / C 操作。可在控制台切换键位。")
        category == GameCategory.NATIVE -> GameProfile(Controls.TOUCH, "原生离线游戏 · 无需网络")
        else -> GameProfile(Controls.TOUCH, "点按画面开始。点击悬浮按钮或按返回键打开控制台。")
    }
}

fun gameArt(game: GameItem): Int = when (game.id) {
    "native_gomoku" -> R.drawable.emoji_game_die
    "native_2048" -> R.drawable.emoji_abacus
    "native_minesweeper" -> R.drawable.emoji_bomb
    "native_snake" -> R.drawable.emoji_snake
    "cubk_pvz" -> R.drawable.emoji_sunflower
    "cubk_slaythespire" -> R.drawable.emoji_joker
    "cubk_undertale" -> R.drawable.emoji_red_heart
    "cubk_deltarune" -> R.drawable.emoji_spade_suit
    "cubk_katanazero" -> R.drawable.emoji_crossed_swords
    "cubk_lunanights" -> R.drawable.emoji_castle
    "cubk_plagueinc" -> R.drawable.emoji_microbe
    "cubk_rebel" -> R.drawable.emoji_shield
    "cubk_buckshot" -> R.drawable.emoji_crystal_ball
    "cubk_mystia" -> R.drawable.emoji_mushroom
    "cubk_papers" -> R.drawable.emoji_identification_card
    "cubk_papasburgeria" -> R.drawable.emoji_hamburger
    "cubk_mindustry" -> R.drawable.emoji_factory
    "cubk_rustedwarfare" -> R.drawable.emoji_gear
    "cubk_ra2" -> R.drawable.emoji_helicopter
    "cubk_th06" -> R.drawable.emoji_airplane
    "cubk_oneshot" -> R.drawable.emoji_light_bulb
    "cubk_ddlcp" -> R.drawable.emoji_ribbon
    "cubk_needy" -> R.drawable.emoji_laptop
    "cubk_noexistence" -> R.drawable.emoji_black_cat
    "cubk_senren" -> R.drawable.emoji_cherry_blossom
    "cubk_sanoba" -> R.drawable.emoji_magic_wand
    "cubk_library" -> R.drawable.emoji_open_file_folder
    "life_restart" -> R.drawable.emoji_sparkling_heart
    "sandspiel" -> R.drawable.emoji_artist_palette
    "little_alchemy" -> R.drawable.emoji_sparkles
    "tatham_puzzles" -> R.drawable.emoji_puzzle_piece
    "wordle" -> R.drawable.emoji_books
    "cupcake_2048" -> R.drawable.emoji_cupcake
    "bubble_shooter" -> R.drawable.emoji_bow_and_arrow
    "chrome_dino" -> R.drawable.emoji_t_rex
    "mikutap" -> R.drawable.emoji_headphone
    "fc_71" -> R.drawable.emoji_alien_monster
    "bruno_truck" -> R.drawable.emoji_joystick
    else -> R.drawable.emoji_video_game
}
