import { EMPTY, Observable, expand, reduce } from 'rxjs';

export interface PageResult<T> {
  content?: T[];
  page?: number;
  last?: boolean;
}

export const MAX_PAGE_SIZE = 100;

export function fetchAllPages<T>(
  fetchPage: (page: number, size: number) => Observable<PageResult<T>>,
): Observable<T[]> {
  return fetchPage(0, MAX_PAGE_SIZE).pipe(
    expand((res) => (res.last === false ? fetchPage((res.page ?? 0) + 1, MAX_PAGE_SIZE) : EMPTY)),
    reduce((all, res) => all.concat(res.content ?? []), [] as T[]),
  );
}
