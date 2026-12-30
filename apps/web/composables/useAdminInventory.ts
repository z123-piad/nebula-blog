import type { ArticleSummary } from '~/types/article'
// The Spring endpoint pages at 100 rows. Keep filters consistent across pages.
export async function loadAdminInventory() {
  const rows:ArticleSummary[]=[]
  for(let page=0;;page++){
    const res=await adminArticlesApi.list(page,100)
    rows.push(...res.content)
    if(res.last || page+1>=res.totalPages) return rows
  }
}
export function tagCounts(rows:ArticleSummary[]){
  const counts=new Map<string,number>()
  for(const row of rows)for(const tag of new Set(row.tags))counts.set(tag,(counts.get(tag)||0)+1)
  return [...counts].sort((a,b)=>b[1]-a[1])
}
