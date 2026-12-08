import type { OrderStatus } from '../types/order';

const COLORS: Record<OrderStatus, string> = {
  CREADO: 'bg-secondary',
  ACEPTADO: 'bg-info text-dark',
  EN_PREPARACION: 'bg-warning text-dark',
  DESPACHADO: 'bg-primary',
  ENTREGADO: 'bg-success',
  CANCELADO: 'bg-danger',
};

// Muestra el estado del pedido con un color distinto por estado.
export function OrderStatusBadge({ status }: { status: OrderStatus }) {
  return <span className={`badge ${COLORS[status] ?? 'bg-secondary'}`}>{status}</span>;
}
