package com.sameerasw.overcast.weather.scene

import com.sameerasw.overcast.weather.model.CityResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.URI
import java.net.URLDecoder

class SceneContributionTest {
    private fun fields(place: CityResult) = URI(SceneContribution.issueUrl(place)).rawQuery.split('&').associate {
        val (key, value) = it.split('=', limit = 2)
        key to URLDecoder.decode(value, "UTF-8")
    }

    @Test fun specialCharactersSurvive() {
        val fields = fields(CityResult("São Paulo & Região", "", "Brasil", -23.5475, -46.63611))
        assertEquals("São Paulo & Região", fields["place"])
        assertEquals("Brasil", fields["country"])
        assertEquals("-23.5475, -46.6361", fields["coordinates"])
    }

    @Test fun fieldsExistInTheIssueForm() {
        val name = ".github/ISSUE_TEMPLATE/scene_contribution.yml"
        val form = listOf(name, "../$name").map(::File).first { it.exists() }.readText().replace("\r\n", "\n")
        (fields(CityResult("Kandy", "", "Sri Lanka", 7.29, 80.63)).keys - setOf("template", "title")).forEach {
            assertTrue(it, form.contains("id: $it\n"))
        }
    }
}
