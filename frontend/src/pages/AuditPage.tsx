import { useEffect, useState } from 'react';
import { getAuditEvents } from '../services/auditService';
import type { AuditEvent, AuditFilters } from '../types/audit';
import type { OrderStatus } from '../types/order';
import { OrderStatusBadge } from '../components/OrderStatusBadge';

const STATUSES: OrderStatus[] = ['CREADO', 'ACEPTADO', 'EN_PREPARACION', 'DESPACHADO', 'ENTREGADO', 'CANCELADO'];

// Timeline de auditoria (solo lectura): quien / que / cuando / desde donde. Los datos vienen de Kafka.
export function AuditPage() {
  const [filters, setFilters] = useState<AuditFilters>({});
  const [events, setEvents] = useState<AuditEvent[]>([]);
  const [total, setTotal] = useState(0);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const search = async (f: AuditFilters) => {
    try {
      setLoading(true);
      setError('');
      const result = await getAuditEvents(f);
      setEvents(result.events);
      setTotal(result.total);
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void search({});
  }, []);

  const set = (key: keyof AuditFilters, value: string) => setFilters({ ...filters, [key]: value });

  return (
    <div className="mt-4">
      <h2>Auditoria</h2>
      <p className="text-muted">Linea de tiempo de eventos de negocio (solo lectura).</p>

      <div className="card mb-3">
        <div className="card-body">
          <div className="row g-2">
            <div className="col-6 col-md-2">
              <input className="form-control" placeholder="# pedido" value={filters.orderId ?? ''}
                onChange={(e) => set('orderId', e.target.value.replace(/\D/g, ''))} />
            </div>
            <div className="col-6 col-md-3">
              <input className="form-control" placeholder="Usuario (correo)" value={filters.actor ?? ''}
                onChange={(e) => set('actor', e.target.value)} />
            </div>
            <div className="col-6 col-md-2">
              <select className="form-select" value={filters.type ?? ''} onChange={(e) => set('type', e.target.value)}>
                <option value="">Tipo de evento</option>
                <option value="PedidoCreado">PedidoCreado</option>
                <option value="PedidoEstadoCambiado">PedidoEstadoCambiado</option>
              </select>
            </div>
            <div className="col-6 col-md-2">
              <select className="form-select" value={filters.status ?? ''} onChange={(e) => set('status', e.target.value)}>
                <option value="">Estado</option>
                {STATUSES.map((s) => (
                  <option key={s} value={s}>{s}</option>
                ))}
              </select>
            </div>
            <div className="col-6 col-md-3">
              <input type="datetime-local" className="form-control" title="Desde (UTC)" value={filters.from ?? ''}
                onChange={(e) => set('from', e.target.value)} />
            </div>
            <div className="col-6 col-md-3">
              <input type="datetime-local" className="form-control" title="Hasta (UTC)" value={filters.to ?? ''}
                onChange={(e) => set('to', e.target.value)} />
            </div>
            <div className="col-12 col-md-auto d-flex gap-2">
              <button className="btn btn-primary" onClick={() => void search(filters)} disabled={loading}>Buscar</button>
              <button className="btn btn-outline-secondary" onClick={() => { setFilters({}); void search({}); }}>Limpiar</button>
            </div>
          </div>
        </div>
      </div>

      {error && <div className="alert alert-danger">{error}</div>}
      <p className="small text-muted">{total} evento(s) encontrados (se muestran los 100 mas recientes).</p>

      <div className="table-responsive">
        <table className="table table-sm table-striped align-middle">
          <thead>
            <tr>
              <th>Cuando (UTC)</th>
              <th>Pedido</th>
              <th>Quien</th>
              <th>Que</th>
              <th>Cambio de estado</th>
              <th>Desde donde</th>
            </tr>
          </thead>
          <tbody>
            {events.map((e) => (
              <tr key={e.id}>
                <td>{e.occurredAt.replace('T', ' ').slice(0, 19)}</td>
                <td>#{e.orderId}</td>
                <td>{e.actorEmail ?? '-'}</td>
                <td>{e.eventType}</td>
                <td>
                  {e.previousStatus ? <><OrderStatusBadge status={e.previousStatus as OrderStatus} /> &rarr; </> : null}
                  <OrderStatusBadge status={e.status as OrderStatus} />
                </td>
                <td className="small text-muted">
                  {e.source}
                  {e.kafkaTopic ? ` | ${e.kafkaTopic} p${e.kafkaPartition} @${e.kafkaOffset}` : ''}
                </td>
              </tr>
            ))}
            {!events.length && !loading && (
              <tr><td colSpan={6} className="text-center text-muted">Sin eventos para los filtros indicados.</td></tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}

function getErrorMessage(err: unknown): string {
  if (err && typeof err === 'object' && 'response' in err) {
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    const response = (err as any).response;
    return response?.data?.message || 'Error al conectar con la API.';
  }
  return 'Error al conectar con la API.';
}
