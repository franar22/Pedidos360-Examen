export interface HourlySales {
  hour: string;
  orders: number;
  sales: number;
}

export interface LeadTimePoint {
  orderId: number;
  minutes: number;
}

export interface Kpis {
  range: string;
  from: string;
  totalOrders: number;
  activeOrders: number;
  totalSales: number;
  averageLeadTimeMinutes: number | null;
  ordersByStatus: Record<string, number>;
  salesByHour: HourlySales[];
  recentLeadTimes: LeadTimePoint[];
}

export interface TopProduct {
  productId: number;
  productName: string;
  units: number;
  revenue: number;
}
