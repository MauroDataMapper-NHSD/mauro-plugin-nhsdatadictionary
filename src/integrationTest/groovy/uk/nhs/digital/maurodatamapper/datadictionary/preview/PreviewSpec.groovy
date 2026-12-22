package uk.nhs.digital.maurodatamapper.datadictionary.preview

import groovy.util.logging.Slf4j
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.micronaut.context.ApplicationContext
import io.micronaut.context.annotation.Property
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.MediaType
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.http.client.multipart.MultipartBody
import io.micronaut.test.extensions.spock.annotation.MicronautTest
import jakarta.inject.Inject
import org.maurodata.api.folder.FolderApi
import org.maurodata.domain.folder.Folder
import org.maurodata.plugin.importer.FileImportParameters
import org.maurodata.plugin.importer.FileParameter
import org.maurodata.web.ListResponse
import spock.lang.Shared
import spock.lang.Specification
import uk.nhs.datadictionary.DataDictionaryImportParameters
import uk.nhs.datadictionary.NhsDDAttribute
import uk.nhs.datadictionary.NhsDataDictionaryImporter
import uk.nhs.datadictionary.NhsDataDictionaryWebsiteExporter
import uk.nhs.datadictionary.github.client.GitHubConfiguration
import uk.nhs.datadictionary.api.AttributeApi
import uk.nhs.datadictionary.api.BusinessDefinitionApi
import uk.nhs.datadictionary.api.ClassApi
import uk.nhs.datadictionary.api.ElementApi
import uk.nhs.datadictionary.api.NhsDataDictionaryApi
import uk.nhs.datadictionary.utils.StereotypedCatalogueItem
import uk.nhs.digital.maurodatamapper.datadictionary.DictionaryIntegrationSpec

import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@Slf4j
@MicronautTest(startApplication = true, environments = ['test'])
class PreviewSpec extends DictionaryIntegrationSpec {

    @Inject
    @Client('/')
    @Shared
    HttpClient client

    @Inject
    @Shared
    NhsDataDictionaryImporter nhsDataDictionaryImporter

    @Inject
    @Shared
    NhsDataDictionaryWebsiteExporter nhsDataDictionaryWebsiteExporter

    @Inject
    @Shared
    GitHubConfiguration gitHubConfiguration

    @Inject
    FolderApi folderApi

    @Inject @Shared ElementApi elementApi
    @Inject @Shared AttributeApi attributeApi
    @Inject @Shared BusinessDefinitionApi businessDefinitionApi
    @Inject @Shared ClassApi classApi



    void setupSpec() {
        rootId = ingestBranch()
    }

    void "list all elements"() {
        when:
        List<StereotypedCatalogueItem> catalogueItems = nhsDataDictionaryAPI.allItemsIndex(rootId)

        then:
        catalogueItems.size() == 9895

        catalogueItems.count { sci ->
            (0..9).find {sci.name.startsWith(it.toString())}
        } == 6


            [a:677, b:385, c:1067, d:598, e:502, f:179, g:209, h:387, i:322, j:33, k:30, l:247, m:471,
        n:440, o: 593, p:1393, q:16, r:606, s:990, t:367, u:154, v:41, w:146, x:2, y:32, z:2].every {alpha, size ->
            System.err.println(alpha)
            System.err.println(catalogueItems.findAll {sci -> sci.name.toLowerCase().startsWith(alpha)}.sort {
                it.name.toLowerCase()
            }.collect {it.name})
            System.err.println(catalogueItems.findAll {sci -> sci.name.toLowerCase().startsWith(alpha)}.sort {
                it.name.toLowerCase()
            }.collect {it.name}.size())
            catalogueItems.findAll {sci -> sci.name.toLowerCase().startsWith(alpha)}.size() == size
        }

/*
    In 'C' the published version has CLINICAL TRIAL IDENTIFIER (e) and CHILDHOOD IMMUNISATION TYPE as both retired and non-retired
       There are two DISCHARGE LETTER ISSUED DATE (COMMUNITY CARE) (e)
       And two PATIENT ORGANISATION END DATE (a)
 */

        catalogueItems.every {
            !it.stereotype.isEmpty() &&
                !it.name.isEmpty() &&
                it.catalogueItemId

        }
    }

    void "Export website"() {
        given:
        byte[] archive = websiteArchive()
        AtomicReference<String> authorization = new AtomicReference<>()
        HttpServer server = HttpServer.create(new InetSocketAddress('127.0.0.1', 0), 0)
        server.createContext('/repos/NHSDigital/DataDictionaryPublication/zipball/master') {
            HttpExchange exchange ->
                authorization.set(exchange.requestHeaders.getFirst('Authorization'))
                exchange.sendResponseHeaders(200, archive.length)
                exchange.responseBody.withCloseable { it.write(archive) }
        }
        server.start()

        String originalApiBaseUrl = gitHubConfiguration.apiBaseUrl
        String originalToken = gitHubConfiguration.token
        gitHubConfiguration.apiBaseUrl = "http://127.0.0.1:${server.address.port}"
        gitHubConfiguration.token = 'test-token'

        when:
        HttpResponse<byte[]> response = folderApi.exportModel(rootId, nhsDataDictionaryWebsiteExporter.namespace, nhsDataDictionaryWebsiteExporter.name, nhsDataDictionaryWebsiteExporter.version)

        then:
        response.body()
        authorization.get() == 'token test-token'

        cleanup:
        gitHubConfiguration.apiBaseUrl = originalApiBaseUrl
        gitHubConfiguration.token = originalToken
        server?.stop(0)
    }

    private static byte[] websiteArchive() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream()
        new ZipOutputStream(bytes).withCloseable { output ->
            output.putNextEntry(new ZipEntry('DataDictionaryPublication-test/Website/test.txt'))
            output.write('test static content'.bytes)
            output.closeEntry()
        }
        bytes.toByteArray()
    }

    void "Preview Attribute"() {
        when:
        List<StereotypedCatalogueItem> attributeList = attributeApi.index(rootId, true)
        List<StereotypedCatalogueItem> businessDefinitionList = businessDefinitionApi.index(rootId, true)

        then:
        attributeList.size() == 2726
        System.err.println(businessDefinitionList.size())
        businessDefinitionList.size() == 1262

        when:
        UUID attributeId = attributeList.find { it.name == "ABDOMINAL X-RAY PERFORMED REASON"}.catalogueItemId
        UUID busDefId = businessDefinitionList.find { it.name == "Abdominal X-Ray"}.catalogueItemId

        Map<String, Object> response = client.toBlocking().retrieve(HttpRequest.GET("api/nhsdd/${rootId}/preview/attributes/${attributeId}"), Map)

        then:
        response.branchId == rootId.toString()
        response.name == "ABDOMINAL X-RAY PERFORMED REASON"
        response.stereotype == "Attribute"
        response.stereotypeForPreview == "attribute"
        response.nationalCodes.size() == 8
        response.retired == false
        response.preparatory == false
        response.shortDescription == "The reason why an Abdominal X-Ray was performed."
        response.dataElements.size() == 1
        response.dataElements[0].name == "ABDOMINAL X-RAY PERFORMED REASON"
        response.dataElements[0].stereotype == "Data Element"
        response.description == "<p>The reason why an     <a href=\"te:NHS Business Definitions|tm:Abdominal X-Ray\">Abdominal X-Ray</a> was performed.  </p>"
        response.alsoKnownAs.size() == 1
        response.alsoKnownAs['Plural'] == "ABDOMINAL X-RAY PERFORMED REASONS"
    }

    void "Preview Element"() {
        when:
        List<StereotypedCatalogueItem> elementList = elementApi.index(rootId, true)
        List<StereotypedCatalogueItem> attributeList = attributeApi.index(rootId, true)
        List<StereotypedCatalogueItem> businessDefinitionList = businessDefinitionApi.index(rootId, true)
        List<StereotypedCatalogueItem> classList = classApi.index(rootId, true)

        then:
        System.err.println(elementList.size())
        elementList.size() == 5323
        //businessDefinitionList.size() == 1260

        when:
        UUID elementId = elementList.find { it.name == "ABBREVIATED MENTAL TEST SCORE"}.catalogueItemId
        UUID busDefId = businessDefinitionList.find { it.name == "Breast Cancer Care Spell"}.catalogueItemId
        UUID busDefId2 = businessDefinitionList.find { it.name == "Abbreviated Mental Test Score"}.catalogueItemId
        UUID classId = classList.find { it.name == "ASSESSMENT TOOL"}.catalogueItemId
        UUID attributeId = attributeList.find { it.name == "PERSON SCORE"}.catalogueItemId

        Map<String, Object> response = client.toBlocking().retrieve(HttpRequest.GET("api/nhsdd/${rootId}/preview/elements/${elementId}"), Map)
        then:
        response.branchId == rootId.toString()
        response.name == "ABBREVIATED MENTAL TEST SCORE"
        response.stereotype == "Data Element"
        response.stereotypeForPreview == "element"
        !response.nationalCodes
        response.retired == false
        response.preparatory == false
        response.shortDescription == "The score taken from an ASSESSMENT TOOL."
        response.formatLength == "max n2"
        response.allAttributesForElement.size() == 1
        response.allAttributesForElement[0].stereotype == "Attribute"
        response.allAttributesForElement[0].name == "PERSON SCORE"
        response.description == "<a href=\"dm:Data Elements|dc:A|de:ABBREVIATED MENTAL TEST SCORE\">ABBREVIATED MENTAL TEST SCORE</a> is the same as attribute <a href=\"dm:Classes and Attributes|dc:PERSON SCORE|de:PERSON SCORE\">PERSON SCORE</a>. <p>    <a href=\"dm:Data Elements|dc:A|de:ABBREVIATED MENTAL TEST SCORE\">ABBREVIATED MENTAL TEST SCORE</a> is recorded during a     <a href=\"te:NHS Business Definitions|tm:Breast Cancer Care Spell\">Breast Cancer Care Spell</a> where the     <a href=\"dm:Classes and Attributes|dc:ASSESSMENT TOOL\">ASSESSMENT TOOL</a> is     <em>'      <a href=\"te:NHS Business Definitions|tm:Abbreviated Mental Test Score\">Abbreviated Mental Test Score</a>'    </em>.  </p>  <p>The score is in the range 0 to 10.</p>"
        response.alsoKnownAs.size() == 1
        response.alsoKnownAs['Plural'] == "ABBREVIATED MENTAL TEST SCORES"
    }




}
