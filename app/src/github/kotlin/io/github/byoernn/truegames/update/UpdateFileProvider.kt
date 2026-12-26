package io.github.byoernn.truegames.update

import androidx.core.content.FileProvider

/** Lets Android's installer read the downloaded update. Own class, so it never clashes with a library's provider. */
class UpdateFileProvider : FileProvider()
