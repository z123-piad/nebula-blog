export default defineEventHandler(async event => {
  await consoleAdmin(event)
  return loadSiteFile('media.json', [] as {id:string,name:string,size:number,time:number}[])
})
