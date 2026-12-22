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

import jakarta.inject.Inject
import org.maurodata.domain.model.AdministeredItem
import uk.nhs.datadictionary.NhsDataDictionary
import uk.nhs.datadictionary.NhsDataDictionaryComponent
import uk.nhs.datadictionary.services.DataDictionaryComponentService
import uk.nhs.datadictionary.services.NhsDataDictionaryService
import uk.nhs.datadictionary.utils.StereotypedCatalogueItem

abstract class DataDictionaryComponentController<T extends AdministeredItem, D extends NhsDataDictionaryComponent> {

    @Inject NhsDataDictionaryService nhsDataDictionaryService

    abstract DataDictionaryComponentService<T, D> getService()

    abstract List<StereotypedCatalogueItem> index(UUID dictionaryId, Boolean includeDeleted)

    abstract List<Map<String, Object>> whereUsed(UUID dictionaryId, UUID itemId)

    abstract D show(UUID dictionaryId, UUID itemId)


    List<StereotypedCatalogueItem> indexHelper(UUID dictionaryId, Boolean includeDeleted) {
        nhsDataDictionaryService.checkAccessRights(dictionaryId)
        getService().index(dictionaryId, nhsDataDictionaryService, includeDeleted)
    }

    D showHelper(UUID dictionaryId, UUID itemId) {
        nhsDataDictionaryService.checkAccessRights(dictionaryId)
        getService().show(dictionaryId, itemId, nhsDataDictionaryService)
    }


    List<Map<String, Object>> whereUsedHelper(UUID dictionaryId, UUID itemId) {
        nhsDataDictionaryService.checkAccessRights(dictionaryId)
        NhsDataDictionary dataDictionary = nhsDataDictionaryService.buildDataDictionary(dictionaryId)
        getService().getWhereUsed(dataDictionary, itemId)
    }

}
