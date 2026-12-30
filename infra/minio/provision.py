"""Run after setup.sh with minio==7.2.20. No access keys in repository or command arguments."""
import os, secrets
from pathlib import Path
from minio import Minio
from minio.minioadmin import MinioAdmin
from minio.credentials import StaticProvider

os.umask(0o077)
root = Path.home()/'.config/nebula-blog/minio'
endpoint = '127.0.0.1:19000'
creds = StaticProvider(*[(root/name).read_text().strip() for name in ('key','password')])
admin = MinioAdmin(endpoint=endpoint, secure=False, credentials=creds)
store = Minio(endpoint, secure=False, credentials=creds)
for target in ('stage','live'):
    bucket = 'nebula-media-' + target
    if not store.bucket_exists(bucket):
        store.make_bucket(bucket)
    env = root/(target+'.env')
    if not env.exists():
        env.write_text(f'NEBULA_MEDIA_BUCKET={bucket}\nNEBULA_MEDIA_ID=nebula-{target}\nNEBULA_MEDIA_SECRET={secrets.token_hex(24)}\n')
    values = dict(line.split('=',1) for line in env.read_text().splitlines())
    user = values['NEBULA_MEDIA_ID']
    policy = {'Version':'2012-10-17','Statement':[
        {'Effect':'Allow','Action':['s3:ListBucket'],'Resource':['arn:aws:s3:::'+bucket]},
        {'Effect':'Allow','Action':['s3:PutObject','s3:GetObject'],'Resource':['arn:aws:s3:::'+bucket+'/images/*']}]}
    admin.policy_add(bucket,policy=policy)
    admin.user_add(user,values['NEBULA_MEDIA_SECRET'])
    admin.policy_set(bucket,user=user)
    app = Minio(endpoint,user,values['NEBULA_MEDIA_SECRET'],secure=False,region='us-east-1')
    print(target, 'objects',sum(1 for _ in app.list_objects(bucket,prefix='images/')))
