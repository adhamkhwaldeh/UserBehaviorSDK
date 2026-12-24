package com.kerberos.trackingSdk.useCases

import com.github.adhamkhwaldeh.commonlibrary.base.domain.BaseFlowUseCase
import com.kerberos.trackingSdk.models.TripModel
import com.kerberos.trackingSdk.repositories.repositories.TripRepository
import kotlinx.coroutines.flow.Flow

class GetCurrentTripUseCase(
    private val tripRepository: TripRepository,
) : BaseFlowUseCase<TripModel?, Void?>() {
    override suspend fun invoke(params: Void?): Flow<TripModel?> = tripRepository.getActiveTrip()
}
