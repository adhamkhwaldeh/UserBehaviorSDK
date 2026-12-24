package com.kerberos.trackingSdk.useCases

import com.github.adhamkhwaldeh.commonlibrary.base.domain.BaseFlowUseCase
import com.kerberos.trackingSdk.models.TripTrackModel
import com.kerberos.trackingSdk.repositories.repositories.TripTrackRepository
import kotlinx.coroutines.flow.Flow

class GetTripTracksUseCase(
    private val tripTrackRepository: TripTrackRepository,
) : BaseFlowUseCase<List<TripTrackModel>, Int>() {
    override suspend fun invoke(params: Int): Flow<List<TripTrackModel>> = tripTrackRepository.getTripTracks(params)
}
