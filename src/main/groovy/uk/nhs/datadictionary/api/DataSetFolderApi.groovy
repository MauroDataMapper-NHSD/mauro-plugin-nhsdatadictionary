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
package uk.nhs.datadictionary.api

import io.micronaut.core.annotation.Nullable
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.QueryValue
import org.maurodata.api.MauroApi
import uk.nhs.datadictionary.NhsDDDataSetFolder
import uk.nhs.datadictionary.utils.StereotypedCatalogueItem

@MauroApi
interface DataSetFolderApi {

    @Get('api/nhsdd/{dictionaryId}/preview/dataSetFolders')
    List<StereotypedCatalogueItem> index(UUID dictionaryId, @Nullable @QueryValue Boolean includeDeleted)

    @Get('api/nhsdd/{dictionaryId}/preview/dataSetFolders/root')
    NhsDDDataSetFolder root(UUID dictionaryId)

    @Get('api/nhsdd/{dictionaryId}/preview/dataSetFolders/{dataSetFolderId}')
    NhsDDDataSetFolder show(UUID dictionaryId, UUID dataSetFolderId)

    @Get('api/nhsdd/{dictionaryId}/preview/dataSetFolders/{dataSetFolderId}/whereUsed')
    List<Map<String, Object>> whereUsed(UUID dictionaryId, UUID dataSetFolderId)
}
