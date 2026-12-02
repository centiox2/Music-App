@file:Suppress("ktlint:standard:max-line-length")

package com.metrolist.shared.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector

/** The Material Symbols the ported lyrics code uses, from Metrolist's generated icon set. */
object MetrolistIcons {
    val Filled: MetrolistIconsFilled = MetrolistIconsFilled
    val Default: MetrolistIconsFilled = MetrolistIconsFilled
    val Outlined: MetrolistIconsOutlined = MetrolistIconsOutlined

    object AutoMirrored {
        object Filled {
            val ArrowBack: ImageVector by lazy {
                materialSymbol(
                    name = "AutoMirrored.Filled.ArrowBack",
                    pathData = "m313-440 224 224-57 56-320-320 320-320 57 56-224 224h487v80H313Z",
                    autoMirror = true,
                )
            }
        }
    }
}

object MetrolistIconsFilled {
    val Add: ImageVector by lazy {
        materialSymbol(
            name = "Filled.Add",
            pathData = "M440-440H200v-80h240v-240h80v240h240v80H520v240h-80v-240Z",
        )
    }

    val Check: ImageVector by lazy {
        materialSymbol(
            name = "Filled.Check",
            pathData = "M382-240 154-468l57-57 171 171 367-367 57 57-424 424Z",
        )
    }

    val Clear: ImageVector by lazy {
        materialSymbol(
            name = "Filled.Clear",
            pathData = "m256-200-56-56 224-224-224-224 56-56 224 224 224-224 56 56-224 224 224 224-56 56-224-224-224 224Z",
        )
    }

    val Close: ImageVector by lazy {
        materialSymbol(
            name = "Filled.Close",
            pathData = "m256-200-56-56 224-224-224-224 56-56 224 224 224-224 56 56-224 224 224 224-56 56-224-224-224 224Z",
        )
    }

    val Remove: ImageVector by lazy {
        materialSymbol(
            name = "Filled.Remove",
            pathData = "M200-440v-80h560v80H200Z",
        )
    }

    val Search: ImageVector by lazy {
        materialSymbol(
            name = "Filled.Search",
            pathData = "M784-120 532-372q-30 24-69 38t-83 14q-109 0-184.5-75.5T120-580q0-109 75.5-184.5T380-840q109 0 184.5 75.5T640-580q0 44-14 83t-38 69l252 252-56 56ZM380-400q75 0 127.5-52.5T560-580q0-75-52.5-127.5T380-760q-75 0-127.5 52.5T200-580q0 75 52.5 127.5T380-400Z",
        )
    }

    val Sync: ImageVector by lazy {
        materialSymbol(
            name = "Filled.Sync",
            pathData = "M160-160v-80h110l-16-14q-49-49-71.5-106.5T160-478q0-111 66.5-197.5T400-790v84q-72 26-116 88.5T240-478q0 45 17 87.5t53 78.5l10 10v-98h80v240H160Zm400-10v-84q72-26 116-88.5T720-482q0-45-17-87.5T650-648l-10-10v98h-80v-240h240v80H690l16 14q49 49 71.5 106.5T800-482q0 111-66.5 197.5T560-170Z",
        )
    }

}

object MetrolistIconsOutlined {
    val Delete: ImageVector by lazy {
        materialSymbol(
            name = "Outlined.Delete",
            pathData = "M280-120q-33 0-56.5-23.5T200-200v-520h-40v-80h200v-40h240v40h200v80h-40v520q0 33-23.5 56.5T680-120H280Zm400-600H280v520h400v-520ZM360-280h80v-360h-80v360Zm160 0h80v-360h-80v360ZM280-720v520-520Z",
        )
    }

    val MoreVert: ImageVector by lazy {
        materialSymbol(
            name = "Outlined.MoreVert",
            pathData = "M480-160q-33 0-56.5-23.5T400-240q0-33 23.5-56.5T480-320q33 0 56.5 23.5T560-240q0 33-23.5 56.5T480-160Zm0-240q-33 0-56.5-23.5T400-480q0-33 23.5-56.5T480-560q33 0 56.5 23.5T560-480q0 33-23.5 56.5T480-400Zm0-240q-33 0-56.5-23.5T400-720q0-33 23.5-56.5T480-800q33 0 56.5 23.5T560-720q0 33-23.5 56.5T480-640Z",
        )
    }

    val Cached: ImageVector by lazy {
        materialSymbol(
            name = "Outlined.Cached",
            pathData = "M482-160q-134 0-228-93t-94-227v-7l-64 64-56-56 160-160 160 160-56 56-64-64v7q0 100 70.5 170T482-240q26 0 51-6t49-18l60 60q-38 22-78 33t-82 11Zm278-161L600-481l56-56 64 64v-7q0-100-70.5-170T478-720q-26 0-51 6t-49 18l-60-60q38-22 78-33t82-11q134 0 228 93t94 227v7l64-64 56 56-160 160Z",
        )
    }

    val Close: ImageVector by lazy {
        materialSymbol(
            name = "Outlined.Close",
            pathData = "m256-200-56-56 224-224-224-224 56-56 224 224 224-224 56 56-224 224 224 224-56 56-224-224-224 224Z",
        )
    }

    val ContentCopy: ImageVector by lazy {
        materialSymbol(
            name = "Outlined.ContentCopy",
            pathData = "M360-240q-33 0-56.5-23.5T280-320v-480q0-33 23.5-56.5T360-880h360q33 0 56.5 23.5T800-800v480q0 33-23.5 56.5T720-240H360Zm0-80h360v-480H360v480ZM200-80q-33 0-56.5-23.5T120-160v-560h80v560h440v80H200Zm160-240v-480 480Z",
        )
    }

    val Edit: ImageVector by lazy {
        materialSymbol(
            name = "Outlined.Edit",
            pathData = "M200-200h57l391-391-57-57-391 391v57Zm-80 80v-170l528-527q12-11 26.5-17t30.5-6q16 0 31 6t26 18l55 56q12 11 17.5 26t5.5 30q0 16-5.5 30.5T817-647L290-120H120Zm640-584-56-56 56 56Zm-141 85-28-29 57 57-29-28Z",
        )
    }

    val FastForward: ImageVector by lazy {
        materialSymbol(
            name = "Outlined.FastForward",
            pathData = "M100-240v-480l360 240-360 240Zm400 0v-480l360 240-360 240ZM180-480Zm400 0Zm-400 90 136-90-136-90v180Zm400 0 136-90-136-90v180Z",
        )
    }

    val KeyboardArrowDown: ImageVector by lazy {
        materialSymbol(
            name = "Outlined.KeyboardArrowDown",
            pathData = "M480-344 240-584l56-56 184 184 184-184 56 56-240 240Z",
        )
    }

    val KeyboardArrowUp: ImageVector by lazy {
        materialSymbol(
            name = "Outlined.KeyboardArrowUp",
            pathData = "M480-528 296-344l-56-56 240-240 240 240-56 56-184-184Z",
        )
    }

    val Replay: ImageVector by lazy {
        materialSymbol(
            name = "Outlined.Replay",
            pathData = "M480-80q-75 0-140.5-28.5t-114-77q-48.5-48.5-77-114T120-440h80q0 117 81.5 198.5T480-160q117 0 198.5-81.5T760-440q0-117-81.5-198.5T480-720h-6l62 62-56 58-160-160 160-160 56 58-62 62h6q75 0 140.5 28.5t114 77q48.5 48.5 77 114T840-440q0 75-28.5 140.5t-77 114q-48.5 48.5-114 77T480-80Z",
        )
    }

    val Search: ImageVector by lazy {
        materialSymbol(
            name = "Outlined.Search",
            pathData = "M784-120 532-372q-30 24-69 38t-83 14q-109 0-184.5-75.5T120-580q0-109 75.5-184.5T380-840q109 0 184.5 75.5T640-580q0 44-14 83t-38 69l252 252-56 56ZM380-400q75 0 127.5-52.5T560-580q0-75-52.5-127.5T380-760q-75 0-127.5 52.5T200-580q0 75 52.5 127.5T380-400Z",
        )
    }

    val Translate: ImageVector by lazy {
        materialSymbol(
            name = "Outlined.Translate",
            pathData = "m476-80 182-480h84L924-80h-84l-43-122H603L560-80h-84ZM160-200l-56-56 202-202q-35-35-63.5-80T190-640h84q20 39 40 68t48 58q33-33 68.5-92.5T484-720H40v-80h280v-80h80v80h280v80H564q-21 72-63 148t-83 116l96 98-30 82-122-125-202 201Zm468-72h144l-72-204-72 204Z",
        )
    }

}
