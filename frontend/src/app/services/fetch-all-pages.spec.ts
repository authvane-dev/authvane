import { of, firstValueFrom } from 'rxjs';
import { fetchAllPages, PageResult } from './fetch-all-pages';

describe('fetchAllPages', () => {
  it('should concatenate all pages until last is true and call fetchPage 3 times', async () => {
    let callCount = 0;
    const fetchPage = (page: number, size: number) => {
      callCount++;
      if (page === 0) {
        return of<PageResult<string>>({
          content: ['a', 'b'],
          page: 0,
          last: false,
        });
      } else if (page === 1) {
        return of<PageResult<string>>({
          content: ['c', 'd'],
          page: 1,
          last: false,
        });
      } else {
        return of<PageResult<string>>({
          content: ['e'],
          page: 2,
          last: true,
        });
      }
    };

    const results = await firstValueFrom(fetchAllPages(fetchPage));
    expect(results).toEqual(['a', 'b', 'c', 'd', 'e']);
    expect(callCount).toBe(3);
  });

  it('should call fetchPage only once for a single page result', async () => {
    let callCount = 0;
    const fetchPage = (page: number, size: number) => {
      callCount++;
      return of<PageResult<string>>({
        content: ['x', 'y'],
        page: 0,
        last: true,
      });
    };

    const results = await firstValueFrom(fetchAllPages(fetchPage));
    expect(results).toEqual(['x', 'y']);
    expect(callCount).toBe(1);
  });
});
