package com.bolaodosvei.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** A foto do perfil é decodificada já reduzida: uma de 48 MP inteira não cabe na memória do app. */
class AvatarSampleSizeTest {

    @Test fun fotoPequenaNaoReduz() = assertEquals(1, avatarSampleSize(400, 300, maxDim = 512))

    @Test fun fotoNoLimiteNaoReduz() = assertEquals(1, avatarSampleSize(1023, 800, maxDim = 512))

    @Test fun fotoDe12MPReduzPor4() = assertEquals(4, avatarSampleSize(4000, 3000, maxDim = 512))

    @Test fun fotoDe48MPReduzPor8() = assertEquals(8, avatarSampleSize(8000, 6000, maxDim = 512))

    @Test fun fotoEmPeUsaOMaiorLado() = assertEquals(8, avatarSampleSize(6000, 8000, maxDim = 512))

    @Test fun dimensaoDesconhecidaNaoReduz() = assertEquals(1, avatarSampleSize(-1, -1, maxDim = 512))
}
