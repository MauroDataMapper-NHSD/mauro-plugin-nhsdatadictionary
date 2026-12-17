package uk.nhs.datadictionary.fhir

import jakarta.inject.Singleton
import org.hl7.fhir.r4.model.CodeSystem
import org.hl7.fhir.r4.model.CodeType
import org.hl7.fhir.r4.model.Coding
import org.hl7.fhir.r4.model.ContactDetail
import org.hl7.fhir.r4.model.ContactPoint
import org.hl7.fhir.r4.model.DateTimeType
import org.hl7.fhir.r4.model.Enumerations
import org.hl7.fhir.r4.model.Identifier
import org.hl7.fhir.r4.model.IntegerType
import org.hl7.fhir.r4.model.Meta
import org.hl7.fhir.r4.model.MetadataResource
import org.hl7.fhir.r4.model.StringType
import org.hl7.fhir.r4.model.ValueSet
import uk.nhs.datadictionary.NhsDDAttribute
import uk.nhs.datadictionary.NhsDDCode
import uk.nhs.datadictionary.NhsDDElement
import uk.nhs.datadictionary.NhsDataDictionary


@Singleton
class FhirService {

    // TODO - take these from system properties
    public static final String URL_PREFIX =  "https://maurotest.datadictionary.nhs.uk/valueSet/"
    public static final String SYSTEM = "https://datadictionary.nhs.uk/V3"
    public static final String IDENTIFIER_PREFIX = "https://datadictionary.nhs.uk/data_dictionary/data_field_notes/"

    MetadataResource defaultMetadataResource(MetadataResource metadataResource, Date releaseDate) {
        metadataResource.tap {
            meta = new Meta().tap {
                versionId = "1.0.0"
                lastUpdated = releaseDate
                security = [
                    new Coding().setSystem("http://ontoserver.csiro.au/CodeSystem/ontoserver-permissions").setCode("DDT.read"),
                    new Coding().setSystem("http://ontoserver.csiro.au/CodeSystem/ontoserver-permissions").setCode("DDT.write")
                ]
            }
            language = "en-GB"
            setDate(releaseDate)
            publisher = "NHS England"
            contact = [
                new ContactDetail().tap {
                    name = "NHS England Data Model and Dictionary Service"
                    telecom = [
                        new ContactPoint().tap {
                            system = ContactPoint.ContactPointSystem.EMAIL
                            value = "information.standards@nhs.net"
                        },
                        new ContactPoint().tap {
                            system = ContactPoint.ContactPointSystem.URL
                            value = "https://datadictionary.nhs.uk/"

                        }]
                    }
                ]

        }
    }

    ValueSet defaultValueSet(Date releaseDate) {
        defaultMetadataResource(new ValueSet().tap {
            copyright = "Copyright © NHS Digital"
        }, releaseDate) as ValueSet

    }



    CodeSystem defaultCodeSystem(Date releaseDate) {
        defaultMetadataResource(new CodeSystem().tap {
            copyright = "Copyright © NHS Digital"
            caseSensitive = false
            hierarchyMeaning = CodeSystem.CodeSystemHierarchyMeaning.ISA
            compositional = false
            versionNeeded = false
            content = CodeSystem.CodeSystemContentMode.COMPLETE
            filter = generateFilters()
            property = generateProperties()
        }, releaseDate) as CodeSystem
    }

    static List<CodeSystem.CodeSystemFilterComponent> generateFilters() {
        [
            new CodeSystem.CodeSystemFilterComponent().tap {filter ->
                filter.code = 'Data Element'
                filter.description = 'Filter to identify which Data Elements a concept relates to'
                [
                    CodeSystem.FilterOperator.IN,
                    CodeSystem.FilterOperator.EQUAL,
                    CodeSystem.FilterOperator.EXISTS,
                    CodeSystem.FilterOperator.NOTIN
                ].each {
                    filter.addOperator(it)
                }
                filter.value = 'Data Element'
            },
            new CodeSystem.CodeSystemFilterComponent().tap {filter ->
                filter.code = 'Data Attribute'
                filter.description = 'Filter to identify which Data Attribute a concept relates to'
                [
                    CodeSystem.FilterOperator.IN,
                    CodeSystem.FilterOperator.EQUAL,
                    CodeSystem.FilterOperator.EXISTS,
                    CodeSystem.FilterOperator.NOTIN
                ].each {
                    filter.addOperator(it)
                }
                filter.value = 'Data Attribute'
            },
            new CodeSystem.CodeSystemFilterComponent().tap {filter ->
                filter.code = 'Publish Date'
                filter.description = 'Filter to enable filtering by Publish date/s'
                [
                    CodeSystem.FilterOperator.IN,
                    CodeSystem.FilterOperator.EQUAL,
                    CodeSystem.FilterOperator.EXISTS,
                    CodeSystem.FilterOperator.NOTIN
                ].each {
                    filter.addOperator(it)
                }
                filter.value = 'Publish Date'
            },
            new CodeSystem.CodeSystemFilterComponent().tap {filter ->
                filter.code = 'Retired Date'
                filter.description = 'Filter to enable filtering by date of retirement'
                [
                    CodeSystem.FilterOperator.IN,
                    CodeSystem.FilterOperator.EQUAL,
                    CodeSystem.FilterOperator.EXISTS,
                    CodeSystem.FilterOperator.NOTIN
                ].each {
                    filter.addOperator(it)
                }
                filter.value = 'Retired Date'
            },
            new CodeSystem.CodeSystemFilterComponent().tap {filter ->
                filter.code = 'status'
                filter.description = 'Filter to identify status of a concept'
                [
                    CodeSystem.FilterOperator.EQUAL,
                    CodeSystem.FilterOperator.NOTIN,
                    CodeSystem.FilterOperator.IN
                ].each {
                    filter.addOperator(it)
                }
                filter.value = 'status'
            },
        ]
    }

    static List<CodeSystem.PropertyComponent> generateProperties() {
        [
            new CodeSystem.PropertyComponent().tap {
                code = 'Data Element'
                description = 'The Data Element that the concept relates to'
                type = CodeSystem.PropertyType.STRING
            },
            new CodeSystem.PropertyComponent().tap {
                code = 'Data Attribute'
                description = 'The Data Attribute that the concept relates to'
                type = CodeSystem.PropertyType.STRING
            },
            new CodeSystem.PropertyComponent().tap {
                code = 'Publish Date'
                description = 'The date on which the concept was first published and/or updated'
                type = CodeSystem.PropertyType.DATETIME
            },
            new CodeSystem.PropertyComponent().tap {
                code = 'Retired Date'
                description = 'The date from which the concept was published as retired'
                type = CodeSystem.PropertyType.DATETIME
            },
            new CodeSystem.PropertyComponent().tap {
                code = 'status'
                uri = 'http://hl7.org/fhir/concept-properties#status'
                description = 'The status of the concept can be one of: draft | active | retired | unknown '
                type = CodeSystem.PropertyType.CODE
            },
            new CodeSystem.PropertyComponent().tap {
                code = 'Web Order'
                description = 'The web page display order to cater for logical groupings'
                type = CodeSystem.PropertyType.INTEGER
            },
            new CodeSystem.PropertyComponent().tap {
                code = 'Web Presentation'
                description = 'HTML snippet which includes links to other items that relate to concept description'
                type = CodeSystem.PropertyType.STRING
            }
        ]
    }


    CodeSystem codeSystemFromAttribute(NhsDDAttribute attribute, Date releaseDate) {

        defaultCodeSystem(releaseDate).tap {
            id = attribute.catalogueItem.id.toString()
            url = attribute.dataDictionaryUrl
            identifier = [
                new Identifier().tap {
                    system = NhsDataDictionary.WEBSITE_URL
                    value = attribute.dataDictionaryUrl
                }
            ]
            name = attribute.name
            title = attribute.getTitleCaseName() ?: attribute.name
            status = attribute.isRetired() ?
                     Enumerations.PublicationStatus.ACTIVE :
                     Enumerations.PublicationStatus.RETIRED
            experimental = attribute.isPreparatory()
            description = "This code system represents a union of any " +
                          "National, Permitted and Default Codes from the NHS Data Dictionary attribute " +
                          "${attribute.name}, " +
                          "${attribute.dataDictionaryUrl} " +
                          "and its linked data elements as of 7th of October 2025. Note that this code system may " +
                          "contain active and retired concepts.  Note: This code system is not guaranteed to be 100% accurate, as it has been reverse engineered. Please " +
                          "ensure that you verify it's contents via the Data Dictionary website before active use. If you identify any mis-matches, we would be grateful if " +
                          "you would notify the information standards helpdesk - please put &#34;DMDS FHIR content&#34; at the root of your email title."
            count = attribute.codes.size()
            concept = []
            NhsDDCode.sortCodes(attribute.codes).eachWithIndex {code, idx ->
                concept.add(
                    conceptFromCode(code, attribute, idx, attribute.getInstantiatedByElements(), releaseDate)
                )
            }
        }
    }

    CodeSystem.ConceptDefinitionComponent conceptFromCode(NhsDDCode ddCode, NhsDDAttribute attribute, int order, Set<NhsDDElement> elements, Date releaseDate) {
        return new CodeSystem.ConceptDefinitionComponent().tap {
            code = ddCode.code
            display = ddCode.description
            definition = ddCode.definition
            property = [
                new CodeSystem.ConceptPropertyComponent().tap() {
                    code = 'Publish Date'
                    value = new DateTimeType(releaseDate)
                },
                new CodeSystem.ConceptPropertyComponent().tap() {
                    code = 'status'
                    value = new CodeType(ddCode.isRetired.toString())
                },
                new CodeSystem.ConceptPropertyComponent().tap() {
                    code = 'Data Attribute'
                    value = new StringType(attribute.name)
                },
                new CodeSystem.ConceptPropertyComponent().tap() {
                    code = 'Web Order'
                    value = new IntegerType(ddCode.webOrder ?: order)
                }
            ]
            elements.each {element ->
                property.add(new CodeSystem.ConceptPropertyComponent().tap() {
                    code = 'Data Element'
                    value = new StringType(element.name)
                })

            }
        }
    }

    ValueSet valueSetFromElement(NhsDDElement element, Date releaseDate) {

        defaultValueSet(releaseDate).tap {
            id = element.catalogueItem.id.toString()
            url = element.dataDictionaryUrl
            identifier = [
                new Identifier().tap {
                    system = NhsDataDictionary.WEBSITE_URL
                    value = element.dataDictionaryUrl
                }
            ]
            name = element.name
            title = element.getTitleCaseName() ?: element.name
            status = element.isRetired() ?
                     Enumerations.PublicationStatus.ACTIVE :
                     Enumerations.PublicationStatus.RETIRED
            experimental = element.isPreparatory()
            description = "This value set represents the active and retired concepts of" +
                          " the NHS Data Dictionary V3 data element ${element.name}. " +
                          "Further information can be found here: ${element.dataDictionaryUrl}" +
                          " Note: This value set is not guaranteed to" +
                          " be 100% accurate, as it has been reverse engineered. Please ensure that you verify it's contents " +
                          "via the Data Dictionary website before active use. If you identify any mis-matches, we would be grateful" +
                          " if you would notify the information standards helpdesk - please put &#34;DMDS FHIR " +
                          "content&#34; at the root of your email title."
            immutable = true
            compose = new ValueSet.ValueSetComposeComponent().tap {

                element.allAttributesForElement.each {attribute ->

                    include = [new ValueSet.ConceptSetComponent().tap {
                        system = attribute.dataDictionaryUrl
                        version = "1.0.0"
                        concept = []
                        NhsDDCode.sortCodes(element.codes.findAll {!it.owningAttribute || (it.owningAttribute.name == attribute.name)}).each {nhsDDCode ->
                            concept.add(new ValueSet.ConceptReferenceComponent().tap {
                                code = nhsDDCode.code
                                display = nhsDDCode.description
                            })
                        }
                    }]

                }
            }
        }
    }


}
