package com.pgmanagement.notification.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pgmanagement.notification.messaging.NotificationTemplates.Message;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationTemplatesTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static NotificationTemplates templates() {
        return new NotificationTemplates("ops@pg.example");
    }

    private static com.fasterxml.jackson.databind.JsonNode json(String text) throws Exception {
        return MAPPER.readTree(text);
    }

    @Test
    void rentDueWithoutAResidentAddressIsUnaddressed() throws Exception {
        Message m = templates().render("RentGenerated", json(
                "{\"invoiceId\":\"i-1\",\"residentId\":\"r-1\",\"billingMonth\":\"2026-02\","
                        + "\"amountDueMinor\":1500000,\"dueDate\":\"2026-02-05\"}")).orElseThrow();

        assertThat(m.template()).isEqualTo("RENT_DUE");
        assertThat(m.recipient()).isNull();
        assertThat(m.body()).contains("INR 15000.00").contains("2026-02-05");
    }

    @Test
    void rentDueGoesToTheResidentWhenTheEventCarriesAnAddress() throws Exception {
        Message m = templates().render("RentGenerated", json(
                "{\"billingMonth\":\"2026-02\",\"amountDueMinor\":150000,\"dueDate\":\"2026-02-05\","
                        + "\"residentEmail\":\"asha@example.com\"}")).orElseThrow();

        assertThat(m.recipient()).isEqualTo("asha@example.com");
    }

    @Test
    void managementMessagesGoToTheOperationsMailbox() throws Exception {
        Message m = templates().render("WorkOrderCreated", json(
                "{\"ticketNo\":\"WO-20260110-ABC123\",\"title\":\"Leaking tap\",\"category\":\"PLUMBING\","
                        + "\"priority\":\"HIGH\"}")).orElseThrow();

        assertThat(m.recipient()).isEqualTo("ops@pg.example");
        assertThat(m.subject()).contains("WO-20260110-ABC123");
        assertThat(m.body()).contains("Leaking tap").contains("PLUMBING");
    }

    @Test
    void noOperationsMailboxMeansUnaddressed() throws Exception {
        Message m = new NotificationTemplates("").render("HousekeepingTaskCreated", json(
                "{\"roomCode\":\"A101\",\"priority\":\"HIGH\",\"scheduledFor\":\"2026-01-10T09:00:00Z\"}")).orElseThrow();

        assertThat(m.recipient()).isNull();
    }

    @Test
    void paymentCompletedSendsNothing() throws Exception {
        assertThat(templates().render("PaymentCompleted", json("{\"paymentId\":\"p-1\"}"))).isEmpty();
    }

    @Test
    void unknownEventsSendNothing() throws Exception {
        assertThat(templates().render("BedAllocated", json("{}"))).isEmpty();
    }
}
