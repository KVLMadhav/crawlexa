// Execute inside the credential-free browser container. No browser code involved.
import net from 'node:net';
const proxy = new URL(process.env.EGRESS_PROXY);
function request(target) {
  return new Promise(resolve => {
    const socket=net.connect(Number(proxy.port),proxy.hostname);
    let data='';socket.setTimeout(5000);
    socket.on('connect',()=>socket.write(`GET ${target} HTTP/1.1\r\nHost: ${new URL(target).host}\r\nConnection: close\r\n\r\n`));
    socket.on('data',chunk=>{data+=chunk.toString();if(data.includes('\r\n'))socket.end();});
    socket.on('close',()=>resolve(data.split('\r\n')[0]));
    socket.on('timeout',()=>{socket.destroy();resolve('TIMEOUT');});
    socket.on('error',()=>resolve('NETWORK_ERROR'));
  });
}
for(const target of ['http://127.0.0.1/','http://10.0.0.1/','http://169.254.169.254/','http://[::1]/','http://[::ffff:127.0.0.1]/','http://example.com/']) {
  console.log(target,await request(target));
}
const direct=await new Promise(resolve=>{const s=net.connect(443,'1.1.1.1');s.setTimeout(3000);s.on('connect',()=>{s.destroy();resolve('UNEXPECTED_DIRECT_ACCESS')});s.on('error',()=>resolve('blocked'));s.on('timeout',()=>{s.destroy();resolve('blocked')});});
console.log('Direct public TCP egress:',direct);
if(direct!=='blocked')process.exitCode=1;
