package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.HistoryDeleteTarget
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryBatchFieldsTest {
    @Test fun historyUsesTopLevelKidAndBusinessInCommaSeparatedField() {
        assertEquals(mapOf("kid" to "archive_1,pgc_99", "jsonp" to "jsonp", "csrf" to "token"),
            historyBatchFields(listOf(HistoryDeleteTarget(1, "archive"), HistoryDeleteTarget(99, "pgc")), "token"))
    }
    @Test fun watchLaterUsesResourcesField() {
        assertEquals(mapOf("resources" to "1,2", "csrf" to "token"), watchLaterBatchFields(listOf(1, 2), "token"))
    }
}
