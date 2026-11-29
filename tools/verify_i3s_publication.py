"""Audit published descriptor coherence. No metadata agreement certifies physical height."""
from pathlib import Path
import argparse,json

def storage(layer):
 result={}
 for field in layer.get('attributeStorageInfo',[]):
  key=field['key']
  if not all(isinstance(v,str) and v for v in [key,field['name'],field.get('attributeValues',{}).get('valueType')]):raise ValueError('Incomplete attribute storage definition')
  if key in result:raise ValueError('Duplicate attribute storage key')
  result[key]=(field['name'],field.get('attributeValues',{}).get('valueType'),json.dumps(field,sort_keys=True,separators=(',',':')))
 return result

def audit(service,layer,node):
 identity=layer.get('id')
 if not (type(identity) is int and identity>=0 or type(identity) is str and identity.isdecimal()):raise ValueError('Missing or invalid direct layer identity')
 selected=[entry for entry in service.get('layers',[]) if type(entry.get('id')) is type(identity) and entry.get('id')==identity]
 if len(selected)!=1:raise ValueError('Missing or ambiguous service layer identity')
 root=selected[0];a,b=storage(root),storage(layer)
 if not b:raise ValueError('Direct layer has no attribute schema to audit')
 conflicts=[dict(key=k,rootName=a[k][0],directName=b[k][0],rootType=a[k][1],directType=b[k][1],storageDefinitionMatches=False) for k in sorted(a.keys()&b.keys()) if a[k]!=b[k]]
 root_vcs=root.get('spatialReference',{}).get('vcsWkid');layer_vcs=layer.get('spatialReference',{}).get('vcsWkid')
 if root_vcs is None and layer_vcs is None:vertical='NO_VERTICAL_REFERENCE_DECLARED'
 elif root_vcs is None:vertical='ROOT_OMITS_LAYER_VERTICAL_REFERENCE'
 elif layer_vcs is None:vertical='LAYER_OMITS_ROOT_VERTICAL_REFERENCE'
 elif root_vcs!=layer_vcs:vertical='CONFLICTING_VERTICAL_REFERENCES'
 else:vertical='DECLARED_VERTICAL_REFERENCES_AGREE'
 node_keys=[]
 for item in node.get('attributeData',[]):
  parts=item['href'].split('/');index=parts.index('attributes');node_keys.append(parts[index+1])
 if len(set(node_keys))!=len(node_keys):raise ValueError('Duplicate node attribute resource')
 version_match=bool(layer.get('version')) and root.get('version')==layer['version'];schema_match=a==b;node_match=set(node_keys)==set(b)
 horizontal_match=bool(layer.get('spatialReference',{}).get('wkid')) and root.get('spatialReference',{}).get('wkid')==layer['spatialReference']['wkid']
 height_config_match=all(root.get(k)==layer.get(k) for k in ['ZFactor','heightModelInfo'])
 return dict(schema=1,layerId=layer.get('id'),rootLayerVersion=root.get('version'),directLayerVersion=layer.get('version'),
  rootFieldCount=len(a),directFieldCount=len(b),rootVersionMatchesDirect=version_match,rootAttributeSchemaMatchesDirect=schema_match,
  storageKeyConflicts=conflicts,rootOnlyStorageKeys=sorted(a.keys()-b.keys()),directOnlyStorageKeys=sorted(b.keys()-a.keys()),
  nodeAttributeKeys=node_keys,nodeAttributeSchemaMatchesDirect=node_match,
  rootVerticalReference=root_vcs,directVerticalReference=layer_vcs,verticalReferenceComparison=vertical,
  horizontalReferenceMatchesDirect=horizontal_match,heightConfigurationMatchesDirect=height_config_match,
  rootCanSupplyAttributeDecoder=version_match and schema_match and node_match,
  rootCanSubstituteVerticalReference=version_match and schema_match and node_match and horizontal_match and height_config_match and vertical=='DECLARED_VERTICAL_REFERENCES_AGREE',
  directOnlyEvidenceMustStayScoped=True,actualVerticalTransformVerified=False,physicalRoadBindingVerified=False,heightExclusionEnabled=False,
  interpretation='Descriptor differences are observed. They do not establish the publisher cause, source survey datum, or a geoid/offset conversion.')

def main():
 p=argparse.ArgumentParser(description=__doc__);p.add_argument('--service',type=Path,required=True);p.add_argument('--layer',type=Path,required=True);p.add_argument('--node',type=Path,required=True);p.add_argument('--output',type=Path,required=True);a=p.parse_args();load=lambda path:json.loads(path.read_text(encoding='utf-8-sig'));result=audit(load(a.service),load(a.layer),load(a.node));a.output.parent.mkdir(parents=True,exist_ok=True);a.output.write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8');print(json.dumps({k:result[k] for k in ['rootFieldCount','directFieldCount','rootCanSupplyAttributeDecoder','verticalReferenceComparison','heightExclusionEnabled']}))
if __name__=='__main__':main()
