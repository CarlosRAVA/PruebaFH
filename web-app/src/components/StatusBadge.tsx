import React from 'react';
import { CheckCircle2, Clock, XCircle } from 'lucide-react';

interface StatusBadgeProps {
  status: string;
}

export const StatusBadge: React.FC<StatusBadgeProps> = ({ status }) => {
  const norm = (status || '').toUpperCase();

  if (norm === 'EXITOSA' || norm === 'CONCILIADA_EXITOSA' || norm === 'ACTIVA') {
    return (
      <span className="badge badge-success">
        <CheckCircle2 size={13} />
        <span>{norm.replace('_', ' ')}</span>
      </span>
    );
  }

  if (norm === 'EN_CONCILIACION' || norm === 'PROCESANDO' || norm === 'PENDIENTE') {
    return (
      <span className="badge badge-warning">
        <Clock size={13} />
        <span>{norm.replace('_', ' ')}</span>
      </span>
    );
  }

  return (
    <span className="badge badge-danger">
      <XCircle size={13} />
      <span>{norm.replace('_', ' ') || 'INACTIVA'}</span>
    </span>
  );
};
