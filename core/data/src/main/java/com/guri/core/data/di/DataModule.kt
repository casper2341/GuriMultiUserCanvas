package com.guri.core.data.di

import com.guri.core.data.repository.CanvasRepository
import com.guri.core.data.repository.GameRepository
import com.guri.core.data.repository.ModerationRepository
import com.guri.core.data.repository.RoomRepository
import com.guri.core.data.repository.UserRepository
import com.guri.core.data.repository.impl.CanvasRepositoryImpl
import com.guri.core.data.repository.impl.GameRepositoryImpl
import com.guri.core.data.repository.impl.ModerationRepositoryImpl
import com.guri.core.data.repository.impl.RoomRepositoryImpl
import com.guri.core.data.repository.impl.UserRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {

    @Binds
    @Singleton
    abstract fun bindUserRepository(impl: UserRepositoryImpl): UserRepository

    @Binds
    @Singleton
    abstract fun bindRoomRepository(impl: RoomRepositoryImpl): RoomRepository

    @Binds
    @Singleton
    abstract fun bindCanvasRepository(impl: CanvasRepositoryImpl): CanvasRepository

    @Binds
    @Singleton
    abstract fun bindGameRepository(impl: GameRepositoryImpl): GameRepository

    @Binds
    @Singleton
    abstract fun bindModerationRepository(impl: ModerationRepositoryImpl): ModerationRepository
} 