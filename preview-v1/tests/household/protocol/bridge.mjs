import {DB} from "./test.mjs";
import worker from "./worker.mjs";
import {createServer} from "node:http";
createServer(async(req,res)=>{
 let body="";for await(const chunk of req)body+=chunk;
 const result=await worker.fetch(new Request("http://127.0.0.1"+req.url,{method:req.method,headers:req.headers,body}),{DB});
 res.writeHead(result.status);res.end(await result.text());
}).listen(17291,"127.0.0.1");
