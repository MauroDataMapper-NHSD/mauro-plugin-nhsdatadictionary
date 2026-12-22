/*
 * Copyright 2020-2025 University of Oxford and NHS England
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * SPDX-License-Identifier: Apache-2.0
 */
package uk.nhs.datadictionary.controllers

import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import io.micronaut.core.annotation.Nullable
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.QueryValue
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule
import jakarta.inject.Inject
import org.maurodata.domain.datamodel.DataElement
import uk.nhs.datadictionary.NhsDDElement
import uk.nhs.datadictionary.api.ElementApi
import uk.nhs.datadictionary.services.ElementService
import uk.nhs.datadictionary.utils.StereotypedCatalogueItem

@CompileStatic
@Controller()
@Secured(SecurityRule.IS_AUTHENTICATED)
@Slf4j
class ElementController extends DataDictionaryComponentController<DataElement, NhsDDElement> implements ElementApi {

    @Inject ElementService service

    @Override
    @Get('api/nhsdd/{dictionaryId}/preview/elements')
    List<StereotypedCatalogueItem> index(UUID dictionaryId, @Nullable @QueryValue Boolean includeDeleted) {
        indexHelper(dictionaryId, includeDeleted)
    }

    @Override
    @Get('api/nhsdd/{dictionaryId}/preview/elements/{elementId}')
    NhsDDElement show(UUID dictionaryId, UUID elementId) {
        showHelper(dictionaryId, elementId)
    }

    @Override
    @Get('api/nhsdd/{dictionaryId}/preview/elements/{elementId}/whereUsed')
    List<Map<String, Object>> whereUsed(UUID dictionaryId, UUID elementId) {
        whereUsedHelper(dictionaryId, elementId)
    }

}
