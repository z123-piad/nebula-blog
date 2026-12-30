// Run using the SDK already installed in the web workspace. Never delete originals.
import { createRequire } from 'node:module'
import { homedir } from 'node:os'
import { join } from 'node:path'
import { mkdir, readFile, writeFile, rename, stat } from 'node:fs/promises'
const require = createRequire(new URL('../../apps/web/package.json',import.meta.url))
const { S3Client,GetObjectCommand } = require('@aws-sdk/client-s3')
process.umask(0o077)
const Bucket=process.env.NEBULA_MEDIA_BUCKET
if (!Bucket) throw new Error('Missing media bucket')
const client=new S3Client({region:'us-east-1', endpoint:'http://127.0.0.1:19000', forcePathStyle:true,
  credentials:{accessKeyId:process.env.NEBULA_MEDIA_ID,secretAccessKey:process.env.NEBULA_MEDIA_SECRET}})
const dir=process.env.NEBULA_SITE_DIR || join(homedir(),'.local/share/nebula-blog')
const dest=join(dir,'media-backups')
await mkdir(dest,{recursive:true})
const catalog=await readFile(join(dir,'media.json'),'utf8').catch(e=>{if(e.code==='ENOENT')return '[]';throw e})
const rows=JSON.parse(catalog)
let copied=0
for(const row of rows){
  if(!/^[a-f0-9-]{36}\.(png|webp|jpg)$/.test(row.id))throw new Error('Invalid image ID')
  const path=join(dest,row.id)
  if((await stat(path).catch(()=>null))?.size===row.size)continue
  const data=row.storage==='MinIO' ? await (await client.send(new GetObjectCommand({Bucket,Key:'images/'+row.id}))).Body.transformToByteArray() : await readFile(join(dir,'media',row.id))
  if(data.length!==row.size) throw new Error('Unexpected image size: '+row.id)
  await writeFile(path+'.partial',data); await rename(path+'.partial',path);copied++
}
await writeFile(join(dest,'catalog.partial'),catalog)
await rename(join(dest,'catalog.partial'),join(dest,'media.json'))
console.log('Catalog entries:',rows.length,'New files:',copied)
