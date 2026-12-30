import sharp from 'sharp'
export default defineEventHandler(async event=>{
  await consoleAdmin(event,true)
  checkConsoleSize(event,5*1024*1024+8192)
  const file=(await readMultipartFormData(event))?.[0]
  if(!file?.filename || file.data.length>5242880)throw createError({statusCode:413,message:'单张图片不能超过 5 MB'})
  const image=sharp(file.data,{limitInputPixels:24000000,failOn:'error'})
  const info=await image.metadata().catch(()=>null)
  if(!info || !['png','jpeg','webp'].includes(info.format)) throw createError({statusCode:415,message:'仅支持 PNG、JPEG 和 WebP'})
  const data=await image.rotate().toBuffer().catch(()=>null)
  if(!data || data.length>5242880)throw createError({statusCode:422,message:'图片解码失败或处理后超过 5 MB'})
  return saveImage(data,file.filename,info.format==='jpeg'?'jpg':info.format)
})
