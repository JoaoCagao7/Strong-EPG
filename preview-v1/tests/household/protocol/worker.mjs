// Private staging only. Households identify themselves with a high entropy bearer.
// The second capability on the primary TV is required to change the layout.
const digest=async value=>Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(value))),n=>n.toString(16).padStart(2,"0")).join("");
const reply=(status,body={})=>Response.json(body,{status,headers:{"Cache-Control":"no-store"}});
const token=s=>typeof s==="string" && /^[A-Za-z0-9_-]{43}$/.test(s);
const sealed=s=>typeof s==="string" && /^[A-Za-z0-9_-]{40,600000}$/.test(s);
export default {
 async fetch(req,{DB}) {
  const path=new URL(req.url).pathname;
  if(path==="/" && req.method==="GET")return reply(200,{service:"StreamNova TV",environment:"Private sync test",protocol:1});
  if(path!=="/v1/home"||req.method!=="POST")return reply(404);
  if(req.headers.get("content-type")!=="application/json")return reply(415);
  if(!(Number(req.headers.get("content-length"))>0 && Number(req.headers.get("content-length"))<=1250000))return reply(413);
  let data;
  try{data=await req.json()}catch{return reply(400)}
  if(!data||!token(data.access))return reply(401);
  const id=await digest(data.access);
  const {owner,rev,layout,progress}=data;
  if(rev===undefined){
   const row=await DB.prepare("SELECT rev,layout,progress FROM homes WHERE id=?").bind(id).first();
   return row?reply(200,row):reply(404);
  }
  if(!Number.isSafeInteger(rev)||rev<0||!sealed(progress))return reply(400);
  let q;
  if(layout!==undefined||rev===0){
   if(!token(owner)||owner===data.access||!sealed(layout))return reply(403);
   const proof=await digest(owner);
   q=rev===0?DB.prepare("INSERT OR IGNORE INTO homes VALUES (?,?,1,?,?)").bind(id,proof,layout,progress):
    DB.prepare("UPDATE homes SET rev=rev+1,layout=?,progress=? WHERE id=? AND rev=? AND owner=?").bind(layout,progress,id,rev,proof);
  }else{
   q=DB.prepare("UPDATE homes SET rev=rev+1,progress=? WHERE id=? AND rev=?").bind(progress,id,rev);
  }
  const result=await q.run();
  return result.meta.changes===1?reply(200,{rev:rev+1}):reply(409);
 }
};
