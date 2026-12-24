package com.aritxonly.bdfun.di

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.AccountRepository
import com.aritxonly.bdfun.core.model.user.QrLogin
import com.aritxonly.bdfun.core.model.user.QrPoll
import com.aritxonly.bdfun.core.model.user.UserProfile

/** B 站登录入口迁移后的空会话适配；账号管理由 HyperSonaAccountActivity 接管。 */
internal class HyperSonaAccountRepository : AccountRepository {
    override suspend fun profile(): Outcome<UserProfile?> = Outcome.Success(null)

    override suspend fun generateQr(): Outcome<QrLogin> =
        Outcome.Failure(AppError.Unknown("登录入口已迁移到 HyperSona 账号管理"))

    override suspend fun pollQr(key: String): Outcome<QrPoll> =
        Outcome.Failure(AppError.Unknown("登录入口已迁移到 HyperSona 账号管理"))

    override fun logout() = Unit
}
