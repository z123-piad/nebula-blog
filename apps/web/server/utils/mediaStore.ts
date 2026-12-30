import { GetObjectCommand, PutObjectCommand, S3Client } from '@aws-sdk/client-s3'
import { mkdir, readFile, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
import { randomUUID } from 'node:crypto'

const bucket=process.env.NEBULA_MEDIA_BUCKET
const store=bucket ? new S3Client({
  region:'us-east-1', endpoint:'http://127.0.0.1:19000', forcePathStyle:true, maxAttempts:2,
  credentials:{accessKeyId:process.env.NEBULA_MEDIA_ID!,secretAccessKey:process.env.NEBULA_MEDIA_SECRET!}
}) : null
export type MediaRow={id:string,name:string,size:number,time:number,storage?:string}
export function mediaRows(){return loadSiteFile<MediaRow[]>('media.json',[])}
// One Nuxt process owns the local catalog. Serialize uploads so quota checks and appends agree.
let queue=Promise.resolve()
export function saveImage(data:Buffer,name:string,ext:string){
  const task=queue.then(async()=>{
    const rows=mediaRows()
    if(rows.reduce((n,f)=>n+f.size,0)+data.length>2*1024**3)throw createError({statusCode:413,message:'媒体库已满'})
    const row={id:randomUUID()+'.'+ext,name:name.slice(0,150),size:data.length,time:Date.now(),storage:store?'MinIO':'本地'}
    if(store){
      await store.send(new PutObjectCommand({Bucket:bucket,Key:'images/'+row.id,Body:data,
        ContentType:'image/'+(ext==='jpg'?'jpeg':ext)}),{abortSignal:AbortSignal.timeout(10000)})
    }else{
      await mkdir(join(consoleDir,'media'),{recursive:true,mode:0o700})
      await writeFile(join(consoleDir,'media',row.id),data,{flag:'wx',mode:0o600})
    }
    saveSiteFile('media.json',[row,...rows]);return row
  })
  queue=task.then(()=>{},()=>{})
  return task
}
export async function fetchImage(id:string){
  const row=mediaRows().find(f=>f.id===id)
  if(row?.storage==='MinIO'){
    if(!store)throw createError({statusCode:503,message:'媒体存储未连接'})
    try{
      const output=await store.send(new GetObjectCommand({Bucket:bucket,Key:'images/'+id}),{abortSignal:AbortSignal.timeout(8000)})
      if(!output.Body)return null
      return Buffer.from(await output.Body.transformToByteArray())
    }catch(e:any){
      if(e.name==='NoSuchKey')return null
      throw createError({statusCode:503,message:'媒体存储暂不可用'})
    }
  }
  return readFile(join(consoleDir,'media',id)).catch(()=>null)
}
