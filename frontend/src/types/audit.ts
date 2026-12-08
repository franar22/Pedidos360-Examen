export interface AuditEvent {
  id: number;
  eventId: string;
  orderId: number;
  eventType: string;
  previousStatus: string | null;
  status: string;
  actorId: string | null;
  actorEmail: string | null;
  customerEmail: string | null;
  source: string;
  kafkaTopic: string | null;
  kafkaPartition: number | null;
  kafkaOffset: number | null;
  occurredAt: string;
  recordedAt: string;
}

export interface AuditFilters {
  orderId?: string;
  actor?: string;
  type?: string;
  status?: string;
  from?: string;
  to?: string;
}
