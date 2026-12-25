package com.pgmanagement.notification.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Turns an event into an email. Management messages go to the operations mailbox.
 * Resident messages go to the address on the event (residentEmail). Producers do not send that yet,
 * so until they do those messages are recorded as unaddressed rather than sent to the wrong person.
 */
@Component
public class NotificationTemplates {

    public record Message(String template, String recipient, String subject, String body) {
    }

    private final String opsRecipient;

    public NotificationTemplates(@Value("${pg.notification.ops-recipient:}") String opsRecipient) {
        this.opsRecipient = opsRecipient.isBlank() ? null : opsRecipient.trim();
    }

    public Optional<Message> render(String eventType, JsonNode p) {
        return switch (eventType) {
            case "ResidentCheckedIn" -> Optional.of(new Message("CHECK_IN_OPS", opsRecipient,
                    "Resident checked in: " + text(p, "fullName"),
                    text(p, "fullName") + " checked into room " + text(p, "roomId")
                            + ", bed " + text(p, "bedId") + ", on " + text(p, "checkInDate") + "."));
            case "ResidentCheckedOut" -> Optional.of(new Message("CHECK_OUT_OPS", opsRecipient,
                    "Resident checked out: " + text(p, "residentId"),
                    "Resident " + text(p, "residentId") + " left room " + text(p, "roomId")
                            + " on " + text(p, "checkOutDate") + "."));
            case "RentGenerated" -> Optional.of(new Message("RENT_DUE", residentAddress(p),
                    "Rent due for " + text(p, "billingMonth"),
                    "Rent of " + inr(p.path("amountDueMinor").asLong()) + " for " + text(p, "billingMonth")
                            + " is due on " + text(p, "dueDate") + "."));
            case "PaymentOverdue" -> Optional.of(new Message("OVERDUE_OPS", opsRecipient,
                    "Overdue rent: " + text(p, "residentId"),
                    "Invoice " + text(p, "invoiceId") + " for " + text(p, "billingMonth") + " is overdue. Balance "
                            + inr(p.path("balanceMinor").asLong()) + ", due " + text(p, "dueDate") + "."));
            case "HousekeepingTaskCreated" -> Optional.of(new Message("CLEANING_TASK_OPS", opsRecipient,
                    "Cleaning task: room " + text(p, "roomCode"),
                    "A " + text(p, "priority") + " cleaning task for room " + text(p, "roomCode")
                            + " is scheduled for " + text(p, "scheduledFor") + "."));
            case "WorkOrderCreated" -> Optional.of(new Message("WORK_ORDER_OPS", opsRecipient,
                    "New work order " + text(p, "ticketNo"),
                    text(p, "title") + " (" + text(p, "category") + ", " + text(p, "priority") + ")."));
            case "WorkOrderCompleted" -> Optional.of(new Message("WORK_ORDER_DONE_OPS", opsRecipient,
                    "Work order completed " + text(p, "ticketNo"),
                    "Work order " + text(p, "ticketNo") + " was completed at " + text(p, "completedAt") + "."));
            default -> Optional.empty();
        };
    }

    private String residentAddress(JsonNode p) {
        String email = text(p, "residentEmail");
        return email.isBlank() ? null : email;
    }

    private static String text(JsonNode p, String field) {
        return p.path(field).asText("");
    }

    static String inr(long minor) {
        return "INR " + BigDecimal.valueOf(minor, 2).toPlainString();
    }
}
