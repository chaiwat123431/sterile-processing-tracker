import { queryOptions } from '@tanstack/react-query'
import { get } from './client.ts'
import type {
  HistoryEvent,
  Load,
  Machine,
  RecallReport,
  SetDetails,
  SetListItem,
  SterilizerLoad,
  UnmatchedRecord,
  WithSets,
} from './types.ts'

const WASHER_POLL_MS = 3_000

export function setPath(barcode: string): string {
  return `/api/sets/${encodeURIComponent(barcode)}`
}

export const setsQuery = queryOptions({
  queryKey: ['sets'],
  queryFn: () => get<SetListItem[]>('/api/sets'),
})

export const setQuery = (barcode: string) =>
  queryOptions({
    queryKey: ['sets', barcode],
    queryFn: () => get<SetDetails>(setPath(barcode)),
  })

export const historyQuery = (barcode: string) =>
  queryOptions({
    queryKey: ['sets', barcode, 'history'],
    queryFn: () => get<HistoryEvent[]>(`${setPath(barcode)}/history`),
  })

export const machinesQuery = queryOptions({
  queryKey: ['machines'],
  queryFn: () => get<Machine[]>('/api/machines'),
})

export const washerLoadsQuery = queryOptions({
  queryKey: ['washer-loads'],
  queryFn: () => get<Load[]>('/api/washer-loads'),
})

export const washerLoadQuery = (id: string) =>
  queryOptions({
    queryKey: ['washer-loads', id],
    queryFn: () => get<WithSets<Load>>(`/api/washer-loads/${id}`),
    // The result comes from the washer, not from a click on this page.
    refetchInterval: (query) =>
      query.state.data?.status === 'STARTED' ? WASHER_POLL_MS : false,
  })

export const unmatchedRecordsQuery = queryOptions({
  queryKey: ['unmatched-records'],
  queryFn: () => get<UnmatchedRecord[]>('/api/cycle-records/unmatched'),
})

export const sterilizerLoadsQuery = queryOptions({
  queryKey: ['sterilizer-loads'],
  queryFn: () => get<SterilizerLoad[]>('/api/sterilizer-loads'),
})

export const sterilizerLoadQuery = (id: string) =>
  queryOptions({
    queryKey: ['sterilizer-loads', id],
    queryFn: () => get<WithSets<SterilizerLoad>>(`/api/sterilizer-loads/${id}`),
  })

export const recallQuery = (id: string) =>
  queryOptions({
    queryKey: ['sterilizer-loads', id, 'recall'],
    queryFn: () => get<RecallReport>(`/api/sterilizer-loads/${id}/recall`),
  })
