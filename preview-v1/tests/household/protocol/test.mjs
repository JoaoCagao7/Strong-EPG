import worker from "./worker.mjs";
import {DatabaseSync} from "node:sqlite";
import {readFileSync} from "node:fs";
import assert from "node:assert/strict";
const sql=new DatabaseSync(":memory:");
sql.exec(readFileSync("0001.sql","utf8"));
export const DB={prepare:q=>({bind:(...args)=>({first:()=>sql.prepare(q).get(...args),run:()=>({meta:sql.prepare(q).run(...args)})})})};
async function post(data,status){
 const body=JSON.stringify(data);
 const r=await worker.fetch(new Request("https://test/v2/home",{method:"POST",body,headers:{"content-type":"application/json","content-length":String(body.length)}}),{DB});
 assert.equal(r.status,status);return r.json();
}
const access="a".repeat(43),owner="b".repeat(43),layout="c".repeat(70),progress="d".repeat(80);
const create={access,owner,layout,progress,rev:0};
await post({access},404);
await post(create,200);
await post(create,409);
await post({...create,rev:1,owner:undefined},403);
await post({...create,rev:1,owner:"e".repeat(43)},409);
await post({access,rev:1,progress:progress+"x"},200);
await post({...create,rev:1},409);
assert.deepEqual(await post({access},200),{layout,rev:2,progress:progress+"x"});
await post({...create,rev:2},200);
await post({access:owner},404);
console.log("Primary lock, account isolation, conflict and secondary progress tests passed");

await post({access,owner:"d".repeat(43),rev:3,remove:true},409);
await post({access,owner,rev:3,remove:true},200);
await post({access},404);
await post({},401);
