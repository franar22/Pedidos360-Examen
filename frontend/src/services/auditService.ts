import { apiClient } from './apiClient';
import type { ApiResponseDTO } from '../types/product';
import type { AuditEvent, AuditFilters } from '../types/audit';

// audit-service (solo lectura): GET /api/audit/events
export const getAuditEvents = async (filters: AuditFilters): Promise<{ events: AuditEvent[]; total: number }> => {
  const params: Record<string, string> = {};
  Object.entries(filters).forEach(([k, v]) => {
    if (v) params[k] = v;
  });
  // el input datetime-local no trae segundos: se completan para el formato ISO del backend
  if (params.from && params.from.length === 16) params.from += ':00';
  if (params.to && params.to.length === 16) params.to += ':59';
  params.size = '100';
  const res = await apiClient.get<ApiResponseDTO<AuditEvent[]>>('/api/audit/events', { params });
  return { events: res.data.data || [], total: res.data.count ?? 0 };
};
