/*
 * Licensed under the EUPL, Version 1.2 or – as soon they will be approved by
 * the European Commission - subsequent versions of the EUPL (the "Licence");
 * You may not use this work except in compliance with the Licence.
 * You may obtain a copy of the Licence at:
 *
 *   https://joinup.ec.europa.eu/software/page/eupl
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Licence is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Licence for the specific language governing permissions and
 * limitations under the Licence.
 */

package org.rutebanken.tiamat.rest.netex.publicationdelivery;

import org.junit.jupiter.api.Test;
import org.rutebanken.netex.model.PublicationDeliveryStructure;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.util.ReflectionTestUtils;
import org.xml.sax.SAXException;

import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.UnmarshalException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class PublicationDeliveryUnmarshallerTest {

    @Test
    public void expectUnmarshalExceptionWhenIncorrectPublicationDeliveryXml() throws IOException, SAXException, JAXBException {

        String notValidPublicationDeliveryXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
                "<PublicationDelivery xmlns=\"http://www.netex.org.uk/netex\" xmlns:ns2=\"http://www.opengis.net/gml/3.2\" xmlns:ns3=\"http://www.siri.org.uk/siri\">\n" +
                "</PublicationDeliivery>";

        InputStream inputStream = new ByteArrayInputStream(notValidPublicationDeliveryXml.getBytes());

        PublicationDeliveryUnmarshaller publicationDeliveryUnmarshaller = new PublicationDeliveryUnmarshaller();

        assertThatThrownBy(() -> publicationDeliveryUnmarshaller.unmarshal(inputStream))
                .isInstanceOf(UnmarshalException.class);

    }

    private static final String LEAK_MARKER = "XXE_LEAK_MARKER_42";

    private static String publicationDeliveryWithDoctype(String doctype, String participantRef) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                doctype + "\n" +
                "<PublicationDelivery xmlns=\"http://www.netex.org.uk/netex\" version=\"1.0\">\n" +
                "  <PublicationTimestamp>2026-01-01T00:00:00</PublicationTimestamp>\n" +
                "  <ParticipantRef>" + participantRef + "</ParticipantRef>\n" +
                "</PublicationDelivery>";
    }

    private static Path leakedFile() throws IOException {
        Path file = Files.createTempFile("xxe-file", ".txt");
        file.toFile().deleteOnExit();
        Files.writeString(file, LEAK_MARKER);
        return file;
    }

    private static void assertRejectedWithoutLeak(PublicationDeliveryUnmarshaller unmarshaller, String xml) {
        Throwable thrown = catchThrowable(() -> unmarshaller.unmarshal(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))));
        assertThat(thrown).isInstanceOf(UnmarshalException.class);
        StringWriter stackTrace = new StringWriter();
        thrown.printStackTrace(new PrintWriter(stackTrace));
        assertThat(stackTrace.toString()).doesNotContain(LEAK_MARKER);
    }

    @Test
    public void rejectsExternalGeneralEntity() throws Exception {
        String xml = publicationDeliveryWithDoctype(
                "<!DOCTYPE PublicationDelivery [<!ENTITY xxe SYSTEM \"" + leakedFile().toUri() + "\">]>", "&xxe;");

        assertRejectedWithoutLeak(new PublicationDeliveryUnmarshaller(), xml);
    }

    @Test
    public void rejectsExternalGeneralEntityWithSchemaValidation() throws Exception {
        PublicationDeliveryUnmarshaller unmarshaller = new PublicationDeliveryUnmarshaller();
        ReflectionTestUtils.setField(unmarshaller, "validateAgainstSchema", true);
        String xml = publicationDeliveryWithDoctype(
                "<!DOCTYPE PublicationDelivery [<!ENTITY xxe SYSTEM \"" + leakedFile().toUri() + "\">]>", "&xxe;");

        assertRejectedWithoutLeak(unmarshaller, xml);
    }

    @Test
    public void rejectsExternalParameterEntity() throws Exception {
        String xml = publicationDeliveryWithDoctype(
                "<!DOCTYPE PublicationDelivery [<!ENTITY % remote SYSTEM \"http://127.0.0.1:1/xxe.dtd\"> %remote;]>", "TEST");

        assertRejectedWithoutLeak(new PublicationDeliveryUnmarshaller(), xml);
    }

    @Test
    public void rejectsDoctypeWithoutEntity() throws Exception {
        String xml = publicationDeliveryWithDoctype("<!DOCTYPE PublicationDelivery>", "TEST");

        assertRejectedWithoutLeak(new PublicationDeliveryUnmarshaller(), xml);
    }

    @Test
    public void unmarshalsPublicationDeliveryWithoutDoctype() throws Exception {
        String xml = publicationDeliveryWithDoctype("", "TEST");

        PublicationDeliveryStructure result = new PublicationDeliveryUnmarshaller()
                .unmarshal(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

        assertThat(result.getParticipantRef()).isEqualTo("TEST");
    }
}
