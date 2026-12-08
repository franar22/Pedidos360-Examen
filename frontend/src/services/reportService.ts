import { apiClient } from './apiClient';
import type { ApiResponseDTO } from '../types/product';
import type { Kpis, TopProduct } from '../types/report';

// report-service (consume Kafka): GET /api/report/kpis y /api/report/top-products
export const getKpis = async (range = 'last24h'): Promise<Kpis> => {
  const res = await apiClient.get<ApiResponseDTO<Kpis>>('/api/report/kpis', { params: { range } });
  return res.data.data;
};

export const getTopProducts = async (range = 'last7d', limit = 5): Promise<TopProduct[]> => {
  const res = await apiClient.get<ApiResponseDTO<TopProduct[]>>('/api/report/top-products', {
    params: { range, limit },
  });
  return res.data.data || [];
};
