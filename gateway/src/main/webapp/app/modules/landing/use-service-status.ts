import { useEffect, useState } from 'react';
import axios from 'axios';

import type { IAppCard } from 'app/shared/model/app-card.model';

export type ServiceAvailability = 'UP' | 'DOWN' | 'NOT_RUNNING';
export type ServiceStatusMap = Record<string, 'UP' | 'DOWN'>;

interface ServiceStatusDto {
  serviceId: string;
  status: 'UP' | 'DOWN';
}

export function useServiceStatus(): ServiceStatusMap | null {
  const [statuses, setStatuses] = useState<ServiceStatusMap | null>(null);

  useEffect(() => {
    let cancelled = false;
    axios
      .get<ServiceStatusDto[]>('api/gateway/service-status')
      .then(response => {
        if (cancelled) return;
        setStatuses(Object.fromEntries(response.data.map(item => [item.serviceId.toLowerCase(), item.status] as const)));
      })
      .catch(() => {
        if (!cancelled) setStatuses(null);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  return statuses;
}

export function serviceStatusFor(card: IAppCard, statuses: ServiceStatusMap | null | undefined): ServiceAvailability | undefined {
  if (!card.serviceKey || !statuses) return undefined;
  return statuses[card.serviceKey.toLowerCase()] ?? 'NOT_RUNNING';
}
