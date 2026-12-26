package com.pgmanagement.workorder.service;

import com.pgmanagement.common.event.EventType;
import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.common.web.PageResponse;
import com.pgmanagement.workorder.domain.Category;
import com.pgmanagement.workorder.domain.Priority;
import com.pgmanagement.workorder.domain.WorkOrder;
import com.pgmanagement.workorder.domain.WorkOrderRepository;
import com.pgmanagement.workorder.domain.WorkOrderStatus;
import com.pgmanagement.workorder.events.WorkOrderEvents;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Maintenance complaints. Technicians can start and complete only the orders assigned to them.
 * Managers and admins can act on any order. Technician IDs are the user IDs from the token.
 */
@Service
public class WorkOrderService {

    public record Report(String from, String to, long total, Map<String, Long> byStatus,
                         Map<String, Long> byCategory, double averageHoursToComplete) {
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final WorkOrderRepository orders;
    private final OutboxWriter outbox;
    private final MongoTemplate mongo;
    private final Clock clock;

    public WorkOrderService(WorkOrderRepository orders, OutboxWriter outbox, MongoTemplate mongo, Clock clock) {
        this.orders = orders;
        this.outbox = outbox;
        this.mongo = mongo;
        this.clock = clock;
    }

    @Transactional
    public WorkOrder create(String residentId, String roomId, Category category, Priority priority,
                            String title, String description, String actor) {
        Instant now = clock.instant();
        WorkOrder order = WorkOrder.open(newTicketNo(now), residentId, roomId, category, priority,
                title, description, actor, now);
        try {
            orders.insert(order);
        } catch (DuplicateKeyException e) {
            // Ticket numbers are random; a collision is possible but rare. The caller can retry.
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Ticket number collision, please retry");
        }
        outbox.write(EventType.WORK_ORDER_CREATED, order.getId(), new WorkOrderEvents.Created(
                order.getId(), order.getTicketNo(), residentId, roomId, category, priority, title));
        return order;
    }

    public WorkOrder get(String id) {
        return orders.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Work order not found"));
    }

    @Transactional
    public WorkOrder assign(String id, String technicianId, String actor) {
        WorkOrder order = get(id);
        order.assign(technicianId, actor, clock.instant());
        return orders.save(order);
    }

    @Transactional
    public WorkOrder start(String id, String actor, boolean privileged) {
        WorkOrder order = get(id);
        requireTechnician(order, actor, privileged, "start");
        order.start(actor, clock.instant());
        return orders.save(order);
    }

    @Transactional
    public WorkOrder complete(String id, String remarks, String actor, boolean privileged) {
        WorkOrder order = get(id);
        requireTechnician(order, actor, privileged, "complete");
        order.complete(remarks, actor, clock.instant());
        orders.save(order);
        outbox.write(EventType.WORK_ORDER_COMPLETED, order.getId(), new WorkOrderEvents.Completed(
                order.getId(), order.getTicketNo(), order.getResidentId(), order.getRoomId(),
                order.getTechnicianId(), order.getCompletedAt()));
        return order;
    }

    @Transactional
    public WorkOrder close(String id, String actor) {
        WorkOrder order = get(id);
        order.close(actor, clock.instant());
        return orders.save(order);
    }

    @Transactional
    public WorkOrder cancel(String id, String reason, String actor) {
        WorkOrder order = get(id);
        order.cancel(reason, actor, clock.instant());
        return orders.save(order);
    }

    @Transactional
    public WorkOrder changePriority(String id, Priority priority, String actor) {
        WorkOrder order = get(id);
        order.changePriority(priority, actor, clock.instant());
        return orders.save(order);
    }

    public PageResponse<WorkOrder> list(WorkOrderStatus status, Category category, String technicianId,
                                        int page, int size) {
        Criteria criteria = new Criteria();
        if (status != null) {
            criteria = criteria.and("status").is(status);
        }
        if (category != null) {
            criteria = criteria.and("category").is(category);
        }
        if (technicianId != null) {
            criteria = criteria.and("technicianId").is(technicianId);
        }
        long total = mongo.count(new Query(criteria), WorkOrder.class);
        Query paged = new Query(criteria)
                .with(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageResponse.of(mongo.find(paged, WorkOrder.class), page, size, total);
    }

    /** Counts by status and category for orders reported in [from, to], and average hours from report to completion. */
    public Report report(LocalDate from, LocalDate to) {
        Instant start = from.atStartOfDay(clock.getZone()).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        List<WorkOrder> inRange = orders.findByCreatedAtBetween(start, end);

        Map<String, Long> byStatus = new TreeMap<>();
        Map<String, Long> byCategory = new TreeMap<>();
        long minutesTotal = 0;
        long timed = 0;
        for (WorkOrder order : inRange) {
            byStatus.merge(order.getStatus().name(), 1L, Long::sum);
            byCategory.merge(order.getCategory().name(), 1L, Long::sum);
            if (order.getCompletedAt() != null) {
                minutesTotal += Duration.between(order.getCreatedAt(), order.getCompletedAt()).toMinutes();
                timed++;
            }
        }
        double averageHours = timed == 0 ? 0 : Math.round((minutesTotal / (double) timed) / 60.0 * 10) / 10.0;
        return new Report(from.toString(), to.toString(), inRange.size(), byStatus, byCategory, averageHours);
    }

    private void requireTechnician(WorkOrder order, String actor, boolean privileged, String action) {
        if (privileged) {
            return;
        }
        if (order.getTechnicianId() == null || !order.getTechnicianId().equals(actor)) {
            throw new AccessDeniedException("Only the assigned technician can " + action + " this work order");
        }
    }

    private String newTicketNo(Instant now) {
        String day = DAY.format(now.atZone(clock.getZone()));
        String random = UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
        return "WO-" + day + "-" + random;
    }
}
