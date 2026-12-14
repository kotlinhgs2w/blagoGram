const http=require('http')
http.createServer((req,res)=>{
 const target=http.request({hostname:'127.0.0.1',port:3000,path:req.url.replace(/^\/rest\/v1/,''),method:req.method,headers:req.headers},out=>{res.writeHead(out.statusCode,out.headers);out.pipe(res)})
 req.pipe(target)
}).listen(3001,'127.0.0.1')
