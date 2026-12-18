package com.imate.recite.core.data.local

import com.imate.recite.core.domain.BankKind
import com.imate.recite.core.domain.ImportMode

suspend fun LibraryDao.requireBank(id: String, kind: BankKind): Category =
    requireNotNull(category(id)?.takeIf { it.kind == kind.name }) { "目标题库不存在或类型不正确" }

suspend fun LibraryDao.requireImportTarget(mode: ImportMode, targetId: String?): Category? = when (mode) {
    ImportMode.GENERAL -> { require(targetId == null) { "通用任务不可指定项目仓库" }; null }
    ImportMode.PROJECT -> requireBank(requireNotNull(targetId) { "请选择项目仓库" }, BankKind.PROJECT)
}

suspend fun LibraryDao.requireImportTarget(job: ImportJob): Category? = requireImportTarget(ImportMode.valueOf(job.importMode), job.targetBankId)
