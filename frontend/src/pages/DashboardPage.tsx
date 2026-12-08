import { useEffect, useState } from 'react';
import { useRoles } from '../auth/useRoles';
import { getOrders } from '../services/orderService';
import { getKpis } from '../services/reportService';
import type { Order } from '../types/order';
import type { Kpis } from '../types/report';
import { OrderStatusBadge } from '../components/OrderStatusBadge';

// Resumen de actividad segun el rol (Admin: KPIs globales | Operador: pedidos en curso | Cliente: sus ultimos pedidos)
export function DashboardPage() {
  const roles = useRoles();
  const isAdmin = roles.includes('ADMIN');
  const isOperador = roles.includes('OPERADOR');
  const isCliente = roles.includes('CLIENTE');
  const isAuditor = roles.includes('AUDITOR');

  const [orders, setOrders] = useState<Order[]>([]);
  const [kpis, setKpis] = useState<Kpis | null>(null);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!isAdmin && !isOperador && !isCliente) return;
    getOrders().then(setOrders).catch(() => setError('No se pudieron cargar los pedidos.'));
    if (isAdmin) {
      getKpis('last24h').then(setKpis).catch(() => setKpis(null));
    }
  }, [isAdmin, isOperador, isCliente]);

  const inProgress = orders.filter((o) => ['CREADO', 'ACEPTADO', 'EN_PREPARACION', 'DESPACHADO'].includes(o.status));
  const pending = orders.filter((o) => o.status === 'CREADO');
  const latest = [...orders].sort((a, b) => (b.id ?? 0) - (a.id ?? 0)).slice(0, 5);

  return (
    <div className="mt-4">
      <h2>Dashboard</h2>
      {error && <div className="alert alert-danger">{error}</div>}

      {isAdmin && (
        <div className="alert alert-primary">
          <strong>Vista Admin:</strong> KPIs globales de las ultimas 24 horas.
          <div className="row g-2 mt-1 text-center">
            <Stat label="Pedidos" value={kpis ? String(kpis.totalOrders) : '-'} />
            <Stat label="Activos" value={kpis ? String(kpis.activeOrders) : '-'} />
            <Stat label="Ventas" value={kpis ? `$${Number(kpis.totalSales).toLocaleString('es-CL')}` : '-'} />
            <Stat label="Lead time" value={kpis?.averageLeadTimeMinutes != null ? `${kpis.averageLeadTimeMinutes} min` : '-'} />
          </div>
        </div>
      )}

      {isOperador && (
        <div className="alert alert-info">
          <strong>Vista Operador:</strong> {inProgress.length} pedido(s) en curso, {pending.length} pendiente(s) de aceptar.
        </div>
      )}

      {isCliente && (
        <div className="alert alert-success">
          <strong>Vista Cliente:</strong> tus ultimos pedidos y su estado actual.
        </div>
      )}

      {isAuditor && (
        <div className="alert alert-secondary">
          <strong>Vista Auditor:</strong> acceso de solo lectura a la linea de tiempo de eventos (menu Auditoria).
        </div>
      )}

      {(isAdmin || isOperador || isCliente) && (
        <table className="table table-sm">
          <thead>
            <tr><th>#</th><th>Items</th><th>Total</th><th>Estado</th></tr>
          </thead>
          <tbody>
            {(isOperador && !isAdmin ? inProgress : latest).map((o) => (
              <tr key={o.id}>
                <td>{o.id}</td>
                <td>{o.items.map((i) => `${i.productName} x${i.quantity}`).join(', ')}</td>
                <td>${o.total?.toLocaleString('es-CL')}</td>
                <td><OrderStatusBadge status={o.status} /></td>
              </tr>
            ))}
            {!orders.length && (
              <tr><td colSpan={4} className="text-center text-muted">Sin pedidos todavia.</td></tr>
            )}
          </tbody>
        </table>
      )}

      {roles.length === 0 && (
        <div className="alert alert-warning">
          Tu usuario no tiene ningun grupo (rol) asignado en Cognito todavia. Pide a un
          administrador que te agregue al grupo ADMIN, OPERADOR, CLIENTE o AUDITOR.
        </div>
      )}
    </div>
  );
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div className="col-6 col-md-3">
      <div className="fs-4 fw-semibold">{value}</div>
      <div className="small">{label}</div>
    </div>
  );
}
